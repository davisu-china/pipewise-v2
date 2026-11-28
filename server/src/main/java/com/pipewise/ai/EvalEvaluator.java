package com.pipewise.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.Json;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 规则评测器（12.2）：字段匹配 + 包含检查。
 * 期望里以 "_" 开头的键是控制指令，不参与字段比较。
 */
@Component
public class EvalEvaluator {

    public record Score(boolean passed, JsonNode detail) {}

    public Score evaluate(JsonNode expected, JsonNode output) {
        ObjectNode detail = Json.obj();
        var fields = Json.arr();
        List<String> failures = new ArrayList<>();

        if (output == null || !output.isObject()) {
            detail.put("reason", "输出不是 JSON 对象");
            detail.set("fields", fields);
            return new Score(false, detail);
        }

        if (expected == null || !expected.isObject() || expected.isEmpty()) {
            detail.put("reason", "样本没有期望字段，只校验输出结构");
            detail.set("fields", fields);
            return new Score(true, detail);
        }

        Iterator<String> names = expected.fieldNames();
        while (names.hasNext()) {
            String key = names.next();
            if (key.startsWith("_")) continue;
            JsonNode exp = expected.get(key);
            JsonNode act = output.get(key);
            boolean ok = same(exp, act);
            ObjectNode item = Json.obj();
            item.put("field", key);
            item.set("expected", exp);
            item.set("actual", act);
            item.put("ok", ok);
            fields.add(item);
            if (!ok) failures.add(key);
        }

        String contains = expected.path("_contains").asText("");
        if (!contains.isBlank()) {
            boolean ok = Json.write(output).contains(contains);
            ObjectNode item = Json.obj();
            item.put("field", "_contains");
            item.put("expected", contains);
            item.put("ok", ok);
            fields.add(item);
            if (!ok) failures.add("_contains");
        }

        detail.set("fields", fields);
        detail.put("failed", String.join(",", failures));
        return new Score(failures.isEmpty(), detail);
    }

    private boolean same(JsonNode a, JsonNode b) {
        if (a == null || b == null) return a == b;
        if (a.isNumber() && b.isNumber()) {
            return Math.abs(a.asDouble() - b.asDouble()) < 0.0001;
        }
        if (a.isTextual() && b.isTextual()) {
            return a.asText().trim().equalsIgnoreCase(b.asText().trim());
        }
        if (a.isArray() && b.isArray()) {
            if (a.size() != b.size()) return false;
            List<String> left = new ArrayList<>(), right = new ArrayList<>();
            a.forEach(n -> left.add(Json.write(n)));
            b.forEach(n -> right.add(Json.write(n)));
            left.sort(String::compareTo);
            right.sort(String::compareTo);
            return left.equals(right);
        }
        return a.equals(b);
    }
}
