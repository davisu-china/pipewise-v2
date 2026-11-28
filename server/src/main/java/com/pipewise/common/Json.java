package com.pipewise.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Json {

    public static final ObjectMapper MAPPER = new ObjectMapper();
    public static final JsonNode EMPTY_OBJECT = MAPPER.createObjectNode();

    private Json() {}

    public static ObjectNode obj() {
        return MAPPER.createObjectNode();
    }

    public static ArrayNode arr() {
        return MAPPER.createArrayNode();
    }

    public static JsonNode parse(String text) {
        try {
            return MAPPER.readTree(text);
        } catch (JsonProcessingException e) {
            throw ApiException.badRequest("非法 JSON: " + e.getOriginalMessage());
        }
    }

    public static JsonNode parseOrNull(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            return MAPPER.readTree(text);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    public static String write(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    public static <T> T treeToValue(JsonNode node, Class<T> type) {
        try {
            return MAPPER.treeToValue(node, type);
        } catch (JsonProcessingException e) {
            throw ApiException.badRequest("结构不匹配: " + e.getOriginalMessage());
        }
    }

    public static JsonNode valueToTree(Object value) {
        return MAPPER.valueToTree(value);
    }

    /** 把节点浅层转成 Map，供表达式引擎使用 */
    public static Map<String, Object> toMap(JsonNode node) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (node != null && node.isObject()) {
            node.fields().forEachRemaining(e -> map.put(e.getKey(), convert(e.getValue())));
        }
        return map;
    }

    public static Object convert(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (node.isTextual()) return node.asText();
        if (node.isNumber()) return node.isIntegralNumber() ? node.asLong() : node.asDouble();
        if (node.isBoolean()) return node.asBoolean();
        if (node.isArray()) {
            var list = new java.util.ArrayList<Object>();
            node.forEach(n -> list.add(convert(n)));
            return list;
        }
        return toMap(node);
    }

    public static boolean has(JsonNode node, String field) {
        return node != null && node.hasNonNull(field);
    }

    public static String text(JsonNode node, String field, String def) {
        return has(node, field) ? node.get(field).asText() : def;
    }

    public static int intVal(JsonNode node, String field, int def) {
        return has(node, field) ? node.get(field).asInt() : def;
    }

    public static boolean boolVal(JsonNode node, String field, boolean def) {
        return has(node, field) ? node.get(field).asBoolean() : def;
    }
}
