package com.example.reportengine.service;

import com.example.reportengine.util.ParamValidator;
import com.example.reportengine.util.PipelineSubstitutor;
import com.example.reportengine.util.CsvExporter;
import org.bson.Document;
import com.mongodb.client.AggregateIterable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

@Service
public class ReportService {

    private final MongoTemplate mongoTemplate;

    public ReportService(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @SuppressWarnings("unchecked")
    public Object executeReport(Map<String, Object> body) {
        String reportName = String.valueOf(body.get("reportName"));
        if (reportName == null || reportName.equals("null")) {
            throw new RuntimeException("Missing reportName");
        }

        Document report = mongoTemplate.getCollection("reports")
                .find(new Document("reportName", reportName))
                .first();
        if (report == null) throw new RuntimeException("Report not found: " + reportName);

        String collection = report.getString("collection");
        Document paramSchemaDoc = (Document) report.get("params");
        Map<String, Map<String, Object>> schema = new HashMap<>();
        if (paramSchemaDoc != null) {
            for (String k : paramSchemaDoc.keySet()) {
                schema.put(k, (Map<String, Object>) paramSchemaDoc.get(k));
            }
        }

        // Validate & resolve (required=true must be provided in body)
        ParamValidator validator = new ParamValidator(schema, body);
        Map<String, Object> resolvedParams = validator.resolveParams();

        // Build pipeline with optional stage removal
        List<Document> pipeline = (List<Document>) report.get("pipeline");
        PipelineSubstitutor substitutor = new PipelineSubstitutor(resolvedParams);
        List<Document> finalPipeline = new ArrayList<>();
        for (Document stage : pipeline) {
            String json = stage.toJson();
            Set<String> keys = PipelineSubstitutor.extractPlaceholderKeys(json);
            boolean missing = false;
            for (String k : keys) {
                if (!resolvedParams.containsKey(k)) {
                    missing = true;
                    break;
                }
            }
            if (missing) continue; // drop stage if any placeholder key is missing (optional param)
            finalPipeline.add((Document) substitutor.substitute(stage));
        }

        boolean export = false;
        if (body.containsKey("export")) {
            Object e = body.get("export");
            export = (e instanceof Boolean b && b) || "true".equalsIgnoreCase(String.valueOf(e));
        }

        if (export) {
            // No pagination in export mode
            AggregateIterable<Document> cur = mongoTemplate.getCollection(collection).aggregate(finalPipeline);
            List<Document> all = new ArrayList<>();
            cur.into(all);
            return CsvExporter.toCsv(all);
        }

        int page = parseInt(body.getOrDefault("page", 1));
        int size = parseInt(body.getOrDefault("size", 20));
        if (page < 1) page = 1;
        if (size < 1) size = 20;
        int skip = (page - 1) * size;

        List<Document> facetData = List.of(new Document("$skip", skip), new Document("$limit", size));
        Document facetStage = new Document("$facet",
                Map.of(
                        "data", facetData,
                        "metadata", List.of(new Document("$count", "total"))
                )
        );

        List<Document> paginatedPipeline = new ArrayList<>(finalPipeline);
        paginatedPipeline.add(facetStage);

        AggregateIterable<Document> cur = mongoTemplate.getCollection(collection).aggregate(paginatedPipeline);
        List<Document> res = new ArrayList<>();
        cur.into(res);

        if (res.isEmpty()) {
            Map<String, Object> out = new HashMap<>();
            out.put("page", page);
            out.put("size", size);
            out.put("total", 0);
            out.put("data", List.of());
            return out;
        }

        Document first = res.get(0);
        List<Document> data = first.getList("data", Document.class, List.of());
        List<Document> meta = first.getList("metadata", Document.class, List.of());
        long total = 0;
        if (!meta.isEmpty()) {
            Object t = meta.get(0).get("total");
            if (t instanceof Number n) total = n.longValue();
        }

        Map<String, Object> out = new HashMap<>();
        out.put("page", page);
        out.put("size", size);
        out.put("total", total);
        out.put("data", data);
        return out;
    }

    private int parseInt(Object o) {
        if (o instanceof Number n) return n.intValue();
        try { return Integer.parseInt(String.valueOf(o)); } catch (Exception e) { return 0; }
    }
}
