package com.example.reportengine.util;

import org.bson.Document;
import org.bson.types.ObjectId;

import java.time.Instant;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PipelineSubstitutor {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(?:(\\w+):)?([\\w.]+)}}");
    private final Map<String, Object> params;

    public PipelineSubstitutor(Map<String, Object> resolvedParams) {
        this.params = resolvedParams != null ? resolvedParams : Map.of();
    }

    public static Set<String> extractPlaceholderKeys(String s) {
        Set<String> keys = new HashSet<>();
        Matcher m = PLACEHOLDER.matcher(s);
        while (m.find()) {
            keys.add(m.group(2));
        }
        return keys;
    }

    public Object substitute(Object node) {
        if (node instanceof Document d) {
            Document out = new Document();
            d.forEach((k, v) -> out.put(k, substitute(v)));
            return out;
        } else if (node instanceof List<?> list) {
            List<Object> out = new ArrayList<>(list.size());
            for (Object v : list) out.add(substitute(v));
            return out;
        } else if (node instanceof String s) {
            return substituteString(s);
        }
        return node;
    }

    private Object substituteString(String s) {
        Matcher m = PLACEHOLDER.matcher(s);
        if (!m.matches()) return s;
        String type = m.group(1);
        String key = m.group(2);
        if (!params.containsKey(key)) throw new RuntimeException("Missing resolved param for placeholder: " + key);
        Object value = params.get(key);
        if (type == null || "string".equals(type)) return value != null ? value.toString() : null;
        return coerce(type, value);
    }

    private Object coerce(String type, Object value) {
        switch (type) {
            case "int":
                if (value instanceof Number) return ((Number) value).intValue();
                return Integer.parseInt(value.toString());
            case "double":
                if (value instanceof Number) return ((Number) value).doubleValue();
                return Double.parseDouble(value.toString());
            case "bool":
                if (value instanceof Boolean) return value;
                return Boolean.parseBoolean(value.toString());
            case "objectId":
                if (value instanceof ObjectId) return value;
                return new ObjectId(value.toString());
            case "date":
                if (value instanceof Instant i) return Date.from(i);
                return Date.from(Instant.parse(value.toString()));
            default:
                return value.toString();
        }
    }
}
