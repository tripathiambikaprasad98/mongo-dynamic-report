package com.example.reportengine.util;

import java.time.LocalDate;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Supports:
 *  - now, now±Xd/M/y
 *  - firstDayOfMonth, lastDayOfMonth
 *  - now.year, now.month, now.day
 *  - Single-reference computed default: {{param}}+30d (dates) or {{param}}+5 (ints)
 */
public class ExpressionEvaluator {

    private static final Pattern SINGLE_REF = Pattern.compile("\\{\\{([a-zA-Z0-9_]+)}}([+-]\\d+[dMy])?");
    private static final Pattern NOW_REL = Pattern.compile("now([+-])(\\d+)([dMy])");

    public static String evaluate(String expr, Map<String, Object> resolvedParams) {
        if (expr == null) return null;
        expr = expr.trim();

        // {{startDate}}+30d / {{min}}+5
        Matcher ref = SINGLE_REF.matcher(expr);
        if (ref.matches()) {
            String refKey = ref.group(1);
            String offset = ref.group(2);
            Object base = resolvedParams.get(refKey);
            if (base == null) throw new RuntimeException("Referenced param not resolved: " + refKey);

            // If base looks like yyyy-MM-dd -> treat as date
            if (base instanceof LocalDate) {
                LocalDate ld = (LocalDate) base;
                if (offset != null) ld = applyDateOffset(ld, offset);
                return ld.toString();
            } else if (base.toString().matches("\\d{4}-\\d{2}-\\d{2}")) {
                LocalDate ld = LocalDate.parse(base.toString());
                if (offset != null) ld = applyDateOffset(ld, offset);
                return ld.toString();
            } else if (base instanceof Number) {
                int v = ((Number) base).intValue();
                if (offset != null) {
                    int delta = Integer.parseInt(offset.substring(1, offset.length() - 1)); // strip unit for int
                    v = offset.startsWith("+") ? v + delta : v - delta;
                }
                return String.valueOf(v);
            }
            return base.toString();
        }

        // Keywords
        if ("now".equals(expr)) return LocalDate.now().toString();
        if ("firstDayOfMonth".equals(expr)) return LocalDate.now().withDayOfMonth(1).toString();
        if ("lastDayOfMonth".equals(expr)) return LocalDate.now().withDayOfMonth(LocalDate.now().lengthOfMonth()).toString();
        if ("now.year".equals(expr)) return String.valueOf(LocalDate.now().getYear());
        if ("now.month".equals(expr)) return String.valueOf(LocalDate.now().getMonthValue());
        if ("now.day".equals(expr)) return String.valueOf(LocalDate.now().getDayOfMonth());

        // now±Xd/M/y
        Matcher rel = NOW_REL.matcher(expr);
        if (rel.matches()) {
            String sign = rel.group(1);
            int amount = Integer.parseInt(rel.group(2));
            String unit = rel.group(3);
            LocalDate base = LocalDate.now();
            return applyDateOffset(base, sign + amount + unit).toString();
        }

        return expr; // literal default
    }

    private static LocalDate applyDateOffset(LocalDate date, String offset) {
        char sign = offset.charAt(0);
        int amount = Integer.parseInt(offset.substring(1, offset.length()-1));
        char unit = offset.charAt(offset.length()-1);
        return switch (unit) {
            case 'd' -> sign == '+' ? date.plusDays(amount) : date.minusDays(amount);
            case 'M' -> sign == '+' ? date.plusMonths(amount) : date.minusMonths(amount);
            case 'y' -> sign == '+' ? date.plusYears(amount) : date.minusYears(amount);
            default -> date;
        };
    }
}
