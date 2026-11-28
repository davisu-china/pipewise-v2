package com.pipewise.engine.node;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.engine.entity.Instance;
import com.pipewise.engine.ExpressionEngine;
import com.pipewise.common.Json;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 处理人解析：user:x / initiator / role:x / expr:...
 * MVP 不做组织架构，role: 保留原样分配给角色字符串。
 */
@Component
public class AssigneeResolver {

    private final ExpressionEngine expressions;

    public AssigneeResolver(ExpressionEngine expressions) {
        this.expressions = expressions;
    }

    public List<String> resolve(JsonNode config, Instance instance) {
        List<String> raw = new ArrayList<>();
        if (config != null) {
            if (config.isArray()) config.forEach(n -> raw.add(n.asText()));
            else if (config.isTextual()) {
                for (String part : config.asText().split(",")) raw.add(part.trim());
            }
        }
        Set<String> result = new LinkedHashSet<>();
        for (String item : raw) {
            if (item == null || item.isBlank()) continue;
            String value = item.trim();
            if (value.equals("initiator")) {
                result.add(instance.getInitiator());
            } else if (value.startsWith("expr:")) {
                Object v = expressions.eval(value.substring(5), Map.of("instance",
                        Map.of("initiator", instance.getInitiator(), "id", instance.getId())));
                if (v != null) result.add(String.valueOf(v));
            } else {
                result.add(value);
            }
        }
        return new ArrayList<>(result);
    }
}
