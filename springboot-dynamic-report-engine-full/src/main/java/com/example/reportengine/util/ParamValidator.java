package com.example.reportengine.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

public class ParamValidator {

    private final Map<String, Map<String, Object>> paramConfig;
    private final Map<String, Object> inputParams;

    public ParamValidator(Map<String, Map<String, Object>> paramConfig,
                          Map<String, Object> inputParams) {
        this.paramConfig = paramConfig != null ? paramConfig : Map.of();
        this.inputParams = inputParams != null ? inputParams : Map.of();
    }

    public Map<String, Object> resolveParams() {
        Map<String, Object> resolved = new HashMap<>();
        Set<String> visiting = new HashSet<>();

        for (String key : paramConfig.keySet()) {
            resolveParam(key, resolved, visiting);
        }
        return resolved;
    }

    private Object resolveParam(String key, Map<String, Object> resolved, Set<String> visiting) {
        if (resolved.containsKey(key)) return resolved.get(key);
        if (visiting.contains(key)) throw new RuntimeException("Circular dependency detected for param: " + key);
        visiting.add(key);

        Map<String, Object> cfg = paramConfig.get(key);
        if (cfg == null) throw new RuntimeException("Unknown parameter config for key: " + key);

        String type = String.valueOf(cfg.getOrDefault("type", "string"));
        boolean required = Boolean.TRUE.equals(cfg.get("required"));
        Object def = cfg.get("default");
        Object raw = inputParams.get(key);

        // Required params must appear in request body map (even if default exists)
        if (required && !inputParams.containsKey(key)) {
            throw new RuntimeException("Missing required parameter: " + key);
        }

        if (raw == null && def != null) {
            String evaluated = ExpressionEvaluator.evaluate(String.valueOf(def), resolved);
            raw = evaluated;
        }

        Object casted = cast(type, raw);

        // validations
        if (cfg.containsKey("min") && casted instanceof Number n) {
            double min = Double.parseDouble(String.valueOf(cfg.get("min")));
            if (n.doubleValue() < min) throw new RuntimeException("Parameter " + key + " must be >= " + min);
        }
        if (cfg.containsKey("max") && casted instanceof Number n2) {
            double max = Double.parseDouble(String.valueOf(cfg.get("max")));
            if (n2.doubleValue() > max) throw new RuntimeException("Parameter " + key + " must be <= " + max);
        }
        if (cfg.containsKey("allowedValues")) {
            @SuppressWarnings("unchecked")
            List<Object> allowed = (List<Object>) cfg.get("allowedValues");
            if (!allowed.contains(casted)) throw new RuntimeException("Parameter " + key + " must be one of " + allowed);
        }

        resolved.put(key, casted);
        visiting.remove(key);
        return casted;
    }

    private Object cast(String type, Object raw) {
        if (raw == null) return null;
        return switch (type) {
            case "int" -> (raw instanceof Number) ? ((Number) raw).intValue() : Integer.parseInt(raw.toString());
            case "double" -> (raw instanceof Number) ? ((Number) raw).doubleValue() : Double.parseDouble(raw.toString());
            case "bool" -> (raw instanceof Boolean) ? raw : Boolean.parseBoolean(raw.toString());
            case "objectId" -> raw.toString(); // coerced later
            case "date" -> {
                // normalize to Instant (from yyyy-MM-dd)
                LocalDate ld = (raw instanceof LocalDate) ? (LocalDate) raw : LocalDate.parse(raw.toString());
                yield ld.atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            default -> raw.toString();
        };
    }
}
