package com.pipewise.form;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.ExpressionEngine;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 表单引擎（MVP 子集，见 15 章 / 35.5）：
 * 字段类型、必填、子表单行数与行校验、联动规则、计算字段（服务端复算）、节点字段权限。
 * 服务端是唯一权威：隐藏字段不下发、只读字段以服务端值为准、越权字段丢弃。
 */
@Component
public class FormEngine {

    private static final Pattern DATE = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");

    private final ExpressionEngine expressions;

    public FormEngine(ExpressionEngine expressions) {
        this.expressions = expressions;
    }

    public JsonNode formOf(JsonNode nodeConfig) {
        return nodeConfig == null ? null : nodeConfig.get("form");
    }

    /** 按节点权限裁剪表单：隐藏字段移除，只读字段标记 */
    public ObjectNode resolve(JsonNode form, Map<String, JsonNode> current) {
        ObjectNode result = Json.obj();
        if (form == null) return result;
        JsonNode fields = form.get("fields");
        JsonNode permissions = form.get("permissions");
        ObjectNode out = Json.obj();
        out.set("fields", Json.arr());
        if (fields != null && fields.isArray()) {
            for (JsonNode field : fields) {
                ObjectNode copy = field.deepCopy();
                String key = copy.path("key").asText();
                String perm = permission(permissions, key);
                if ("HIDDEN".equals(perm)) continue;
                if ("READONLY".equals(perm)) copy.put("readonly", true);
                if ("EDIT_REQUIRED".equals(perm)) copy.put("required", true);
                ((ArrayNode) out.get("fields")).add(copy);
            }
        }
        if (form.has("rules")) out.set("rules", form.get("rules"));
        out.set("permissions", permissions == null ? Json.obj() : permissions);
        return out;
    }

    /**
     * 校验并归一化提交内容。返回可直接写入流程变量的对象。
     */
    public ObjectNode validate(JsonNode form, JsonNode input, Map<String, JsonNode> current) {
        ObjectNode data = Json.obj();
        if (form == null) {
            if (input != null && input.isObject()) input.fields().forEachRemaining(e -> data.set(e.getKey(), e.getValue()));
            return data;
        }

        JsonNode fields = form.get("fields");
        if (fields == null || !fields.isArray()) return data;

        Map<String, Object> dataMap = new LinkedHashMap<>();
        if (input != null && input.isObject()) {
            input.fields().forEachRemaining(e -> dataMap.put(e.getKey(), Json.convert(e.getValue())));
        }
        Map<String, Object> env = new LinkedHashMap<>();
        env.put("data", dataMap);

        Map<String, RuleState> rules = applyRules(form.get("rules"), env);
        JsonNode permissions = form.get("permissions");
        List<Map<String, Object>> errors = new ArrayList<>();

        for (JsonNode field : fields) {
            String key = field.path("key").asText();
            String type = field.path("type").asText("text");
            String perm = permission(permissions, key);

            if ("HIDDEN".equals(perm) || (rules.containsKey(key) && rules.get(key).hidden)) {
                continue;
            }
            if ("static".equals(type)) continue;

            if ("computed".equals(type)) {
                JsonNode computed = compute(field, env);
                data.set(key, computed);
                if (computed != null) dataMap.put(key, Json.convert(computed));
                continue;
            }

            JsonNode raw;
            if ("READONLY".equals(perm)) {
                raw = current == null ? null : current.get(key);
            } else {
                raw = input == null ? null : input.get(key);
            }

            boolean required = Json.boolVal(field, "required", false)
                    || ("EDIT_REQUIRED".equals(perm))
                    || (rules.containsKey(key) && rules.get(key).required);

            JsonNode normalized = normalize(field, raw, key, errors);
            if (required && (normalized == null || isBlank(normalized))) {
                errors.add(Map.of("field", key, "message", label(field) + " 不能为空"));
                continue;
            }
            if (normalized != null) data.set(key, normalized);
        }

        if (!errors.isEmpty()) {
            throw ApiException.invalid("FORM_INVALID", "表单校验失败", errors);
        }
        return data;
    }

    private JsonNode normalize(JsonNode field, JsonNode raw, String key, List<Map<String, Object>> errors) {
        String type = field.path("type").asText("text");
        if (raw == null || raw.isNull()) return null;

        switch (type) {
            case "number", "money" -> {
                if (!raw.isNumber()) {
                    try {
                        double d = Double.parseDouble(raw.asText());
                        return Json.valueToTree(d);
                    } catch (NumberFormatException e) {
                        errors.add(Map.of("field", key, "message", label(field) + " 必须是数字"));
                        return null;
                    }
                }
                return raw;
            }
            case "date" -> {
                if (raw.isTextual() && DATE.matcher(raw.asText()).matches()) return raw;
                errors.add(Map.of("field", key, "message", label(field) + " 日期格式应为 YYYY-MM-DD"));
                return null;
            }
            case "switch" -> {
                if (raw.isBoolean()) return raw;
                return Json.valueToTree("true".equalsIgnoreCase(raw.asText()));
            }
            case "select" -> {
                JsonNode options = field.get("options");
                if (options != null && options.isArray()) {
                    boolean ok = false;
                    for (JsonNode o : options) if (o.asText().equals(raw.asText())) { ok = true; break; }
                    if (!ok) {
                        errors.add(Map.of("field", key, "message", label(field) + " 取值不在可选范围内"));
                        return null;
                    }
                }
                return Json.valueToTree(raw.asText());
            }
            case "multiselect" -> {
                if (!raw.isArray()) return null;
                return raw;
            }
            case "subform" -> {
                if (!raw.isArray()) {
                    errors.add(Map.of("field", key, "message", label(field) + " 应为明细行数组"));
                    return null;
                }
                int maxRows = Json.intVal(field, "maxRows", 200);
                if (raw.size() > maxRows) {
                    errors.add(Map.of("field", key, "message", label(field) + " 最多 " + maxRows + " 行，当前 " + raw.size() + " 行"));
                    return null;
                }
                ArrayNode rows = Json.arr();
                int index = 1;
                for (JsonNode row : raw) {
                    ObjectNode normalized = Json.obj();
                    JsonNode columns = field.get("columns");
                    if (columns != null && columns.isArray()) {
                        for (JsonNode col : columns) {
                            String colKey = col.path("key").asText();
                            JsonNode value = row.get(colKey);
                            if (Json.boolVal(col, "required", false) && (value == null || isBlank(value))) {
                                errors.add(Map.of("field", key, "row", index, "column", colKey,
                                        "message", label(field) + " 第 " + index + " 行 " + label(col) + " 不能为空"));
                                continue;
                            }
                            if (value != null) normalized.set(colKey, value);
                        }
                    }
                    normalized.put("rowId", row.hasNonNull("rowId") ? row.get("rowId").asText() : "r" + index);
                    rows.add(normalized);
                    index++;
                }
                return rows;
            }
            default -> {
                return Json.valueToTree(raw.asText());
            }
        }
    }

    private JsonNode compute(JsonNode field, Map<String, Object> env) {
        String expr = Json.text(field, "expr", null);
        if (expr == null) return null;
        try {
            return Json.valueToTree(expressions.eval(expr, env));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private record RuleState(boolean hidden, boolean required) {}

    private Map<String, RuleState> applyRules(JsonNode rules, Map<String, Object> env) {
        Map<String, RuleState> state = new LinkedHashMap<>();
        if (rules == null || !rules.isArray()) return state;
        for (JsonNode rule : rules) {
            String target = Json.text(rule, "target", null);
            if (target == null) continue;
            boolean when;
            try {
                String cond = Json.text(rule, "when", null);
                when = cond == null || cond.isBlank() || expressions.evalBoolean(cond, env);
            } catch (RuntimeException e) {
                continue;
            }
            if (!when) continue;

            RuleState current = state.getOrDefault(target, new RuleState(false, false));
            JsonNode action = rule.get("do");
            boolean hidden = current.hidden;
            boolean required = current.required;

            if (action != null) {
                if (action.has("visible")) hidden = !action.get("visible").asBoolean();
                if (action.has("readonly") && action.get("readonly").asBoolean()) hidden = hidden;
                if (action.has("required")) required = action.get("required").asBoolean();
            }
            state.put(target, new RuleState(hidden, required));
        }
        return state;
    }

    private String permission(JsonNode permissions, String key) {
        if (permissions == null || !permissions.isObject()) return "EDIT";
        JsonNode value = permissions.get(key);
        if (value == null) value = permissions.get("*");
        return value == null ? "EDIT" : value.asText().toUpperCase();
    }

    private boolean isBlank(JsonNode node) {
        if (node == null || node.isNull()) return true;
        if (node.isTextual()) return node.asText().isBlank();
        if (node.isArray()) return node.isEmpty();
        return false;
    }

    private String label(JsonNode field) {
        String label = Json.text(field, "label", null);
        return label == null ? Json.text(field, "key", "字段") : label;
    }
}
