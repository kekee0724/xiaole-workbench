package com.xiaole.workbench.ruleflow.support;

import tools.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 规则与流程共享的条件表达式求值器。
 * 条件结构：{"combinator":"AND|OR","conditions":[{"field":"prizeValue","operator":"GTE","value":200}, ...]}
 * 支持 conditions 内嵌子组（AND/OR 组合），每个条件输出逐项解释（字段实际值、运算符、期望值、是否通过）。
 */
public final class ConditionEvaluator {

    private ConditionEvaluator() {}

    public record Explanation(
            String field, String operator, Object expected, Object actual,
            boolean passed, String note) {}

    public record Result(boolean passed, List<Explanation> explanations, String reason) {}

    /** 对 JSON 条件表达式求值，输出全部叶子条件的逐项解释。 */
    public static Result evaluate(String conditionsJson, Map<String, Object> fields) {
        if (conditionsJson == null || conditionsJson.isBlank()) {
            return new Result(true, List.of(), "无条件表达式，默认通过");
        }
        JsonNode root = (JsonNode) JsonSupport.tree(conditionsJson);
        List<Explanation> explanations = new ArrayList<>();
        boolean passed = evaluateNode(root, fields, explanations);
        String reason = passed
                ? "条件表达式全部满足（" + explanations.size() + " 项逐条通过）"
                : "条件表达式未满足（" + explanations.stream().filter(e -> !e.passed()).count()
                        + "/" + explanations.size() + " 项未通过）";
        return new Result(passed, explanations, reason);
    }

    private static boolean evaluateNode(JsonNode node, Map<String, Object> fields, List<Explanation> out) {
        if (node == null || node.isNull()) return true;
        if (node.has("combinator") && node.has("conditions")) {
            String combinator = node.path("combinator").asString("AND").toUpperCase();
            List<Explanation> branch = new ArrayList<>();
            List<Boolean> results = new ArrayList<>();
            for (JsonNode child : node.path("conditions")) {
                results.add(evaluateNode(child, fields, branch));
            }
            out.addAll(branch);
            if (results.isEmpty()) return true;
            return "OR".equals(combinator)
                    ? results.stream().anyMatch(Boolean::booleanValue)
                    : results.stream().allMatch(Boolean::booleanValue);
        }
        String field = node.path("field").asString("");
        String operator = node.path("operator").asString("EQ").toUpperCase();
        Object expected = toJava(node.get("value"));
        Object actual = fields.get(field);
        boolean passed = compare(actual, operator, expected);
        String note = passed ? "通过" : "未通过";
        out.add(new Explanation(field, operator, expected, actual, passed, note));
        return passed;
    }

    private static Object toJava(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (node.isNumber()) return node.decimalValue();
        if (node.isBoolean()) return node.asBoolean();
        if (node.isArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonNode item : node) list.add(toJava(item));
            return list;
        }
        if (node.isObject()) return JsonSupport.map(node.toString());
        return node.asString();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean compare(Object actual, String operator, Object expected) {
        switch (operator) {
            case "EQ":
                return equalsValue(actual, expected);
            case "NE":
                return !equalsValue(actual, expected);
            case "GT":
            case "GTE":
            case "LT":
            case "LTE": {
                if (actual == null || expected == null) return false;
                int cmp = compareValues(actual, expected);
                switch (operator) {
                    case "GT": return cmp > 0;
                    case "GTE": return cmp >= 0;
                    case "LT": return cmp < 0;
                    default: return cmp <= 0;
                }
            }
            case "IN": {
                if (actual == null || !(expected instanceof List<?> list)) return false;
                return list.stream().anyMatch(item -> equalsValue(actual, item));
            }
            case "CONTAINS": {
                if (actual == null || expected == null) return false;
                return String.valueOf(actual).toLowerCase()
                        .contains(String.valueOf(expected).toLowerCase());
            }
            case "NOT_EMPTY": {
                if (actual == null) return false;
                if (actual instanceof String s) return !s.isBlank();
                if (actual instanceof List<?> l) return !l.isEmpty();
                return true;
            }
            default:
                throw new IllegalArgumentException("不支持的条件运算符: " + operator);
        }
    }

    private static boolean equalsValue(Object actual, Object expected) {
        if (actual == null || expected == null) return actual == expected;
        if (actual instanceof Number || expected instanceof Number) {
            try {
                return decimal(actual).compareTo(decimal(expected)) == 0;
            } catch (NumberFormatException ignored) {
                return String.valueOf(actual).equals(String.valueOf(expected));
            }
        }
        return String.valueOf(actual).equals(String.valueOf(expected));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static int compareValues(Object actual, Object expected) {
        if (actual instanceof Number || expected instanceof Number) {
            return decimal(actual).compareTo(decimal(expected));
        }
        return ((Comparable) actual).compareTo(expected);
    }

    private static BigDecimal decimal(Object value) {
        if (value instanceof BigDecimal bd) return bd;
        return new BigDecimal(String.valueOf(value));
    }
}
