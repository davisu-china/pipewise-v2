package com.pipewise.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.Json;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 模拟模型服务：确定性输出，用于本地开发与自动化测试。
 * 约定：输入里的 mockError 触发失败；mockConfidence 覆盖置信度。
 */
@Component
@ConditionalOnProperty(name = "pipewise.ai.provider", havingValue = "mock", matchIfMissing = true)
public class MockModelProvider implements ModelProvider {

    @Override
    public String name() { return "mock"; }

    @Override
    public ModelResponse complete(ModelRequest request) {
        JsonNode input = request.input() == null ? Json.obj() : request.input();

        if (input.hasNonNull("mockError")) {
            throw new ModelException(input.get("mockError").asText(), false);
        }

        ObjectNode output = Json.obj();
        double confidence = input.hasNonNull("mockConfidence") ? input.get("mockConfidence").asDouble() : 0.9;

        if (input.hasNonNull("amount")) {
            double amount = input.get("amount").asDouble();
            String level = amount > 500000 ? "high" : "low";
            output.put("riskLevel", level);
            output.put("summary", level.equals("high")
                    ? "合同金额较大且付款周期偏长，建议法务复核。"
                    : "合同风险可控。");
            var points = Json.arr();
            if (level.equals("high")) {
                points.add(Json.obj().put("title", "付款周期过长").put("clause", "第 5.2 条"));
            }
            output.set("riskPoints", points);
        } else {
            output.put("summary", "模拟结果");
            output.set("result", input);
        }

        output.put("confidence", confidence);
        String content = Json.write(output);
        int inputTokens = Math.max(1, Json.write(input).length() / 2);
        return new ModelResponse(content, inputTokens, content.length() / 2, request.model());
    }
}
