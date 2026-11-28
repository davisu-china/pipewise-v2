package com.pipewise.engine.node;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.Json;
import com.pipewise.engine.StepContext;
import com.pipewise.engine.StepResult;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 赋值节点：用表达式计算并写回变量 */
@Component
public class AssignExecutor implements NodeExecutor {

    @Override
    public String type() { return "assign"; }

    @Override
    public StepResult enter(StepContext ctx) {
        Map<String, JsonNode> patch = new LinkedHashMap<>();
        JsonNode assignments = ctx.cfg("assignments");
        if (assignments != null && assignments.isArray()) {
            for (JsonNode item : assignments) {
                String var = Json.text(item, "var", null);
                String expr = Json.text(item, "expr", null);
                if (var == null || expr == null) continue;
                patch.put(var, Json.valueToTree(ctx.eval(expr)));
            }
        }
        ObjectNode output = Json.obj();
        patch.forEach(output::set);
        return new StepResult.Completed("ok", patch, output);
    }
}
