package com.example.reportengine.util;

import org.bson.Document;
import java.util.*;
import java.util.stream.Collectors;

public class CsvExporter {
    public static String toCsv(List<Document> documents) {
        if (documents == null || documents.isEmpty()) {
            return "";
        }
        // Collect stable sorted headers for deterministic CSV
        Set<String> headers = new LinkedHashSet<>();
        for (Document d : documents) headers.addAll(d.keySet());

        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", headers)).append("\n");

        for (Document doc : documents) {
            String row = headers.stream()
                    .map(h -> escape(csvValue(doc.get(h))))
                    .collect(Collectors.joining(","));
            sb.append(row).append("\n");
        }
        return sb.toString();
    }

    private static String csvValue(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static String escape(String s) {
        if (s == null) return "";
        boolean needsQuotes = s.contains(",") || s.contains("\n") || s.contains("\\");
        String esc = s.replace("\\", "\\\\").replace("\n", " ").replace("\r", " ");
        return needsQuotes ? ("\"" + esc.replace("\"", "\\\"") + "\"") : esc;
    }
}
