package com.xiaole.workbench.ruleflow.support;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import java.util.List;
import java.util.Map;

/** JSON 序列化工具：规则/流程定义中的条件、动作与流程变量统一以 MySQL JSON 列存储。 */
public final class JsonSupport {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private JsonSupport() {}

    public static String write(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("JSON 序列化失败: " + ex.getOriginalMessage());
        }
    }

    public static Map<String, Object> map(String json) {
        if (json == null || json.isBlank()) return Map.of();
        return read(json, new TypeReference<Map<String, Object>>() {});
    }

    public static List<Map<String, Object>> list(String json) {
        if (json == null || json.isBlank()) return List.of();
        return read(json, new TypeReference<List<Map<String, Object>>>() {});
    }

    public static <T> T read(String json, TypeReference<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("JSON 解析失败: " + ex.getOriginalMessage());
        }
    }

    public static Object tree(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("JSON 解析失败: " + ex.getOriginalMessage());
        }
    }

    /** 将任意 JSON 标量规整为 Comparable 友好的 Java 类型。 */
    public static Object normalize(Object value) {
        if (value instanceof Number n) return n.doubleValue();
        return value;
    }
}
