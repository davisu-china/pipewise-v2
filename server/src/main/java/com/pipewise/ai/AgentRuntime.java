package com.pipewise.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.Json;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Agent 运行时：组装提示词 → 调模型 → 解析结构化输出 → 置信度。
 * 三个调用方（流程活动、测试台、评测）共用这一套。
 */
@Component
public class AgentRuntime {

    private final ModelProvider provider;
    private com.pipewise.knowledge.KnowledgeService knowledge;

    public AgentRuntime(ModelProvider provider) {
        this.provider = provider;
    }

    @Autowired(required = false)
    void setKnowledge(com.pipewise.knowledge.KnowledgeService knowledge) {
        this.knowledge = knowledge;
    }

    public record Result(JsonNode output, double confidence, String model,
                         int inputTokens, int outputTokens, BigDecimal cost,
                         long latencyMs, String errorCode, String errorDetail) {
        public boolean ok() { return errorCode == null; }
    }

    public Result run(JsonNode spec, JsonNode input) {
        long start = System.currentTimeMillis();
        try {
            String model = spec.path("modelPolicy").path("primary").asText(null);
            double temperature = spec.path("modelPolicy").path("temperature").asDouble(0);
            int maxTokens = spec.path("modelPolicy").path("maxOutputTokens").asInt(2000);

            String system = spec.path("systemPrompt").asText("");
            String user = buildUser(spec.path("userTemplate").asText(""), input);
            user = withKnowledge(spec, input, user);

            ModelProvider.ModelResponse response = provider.complete(
                    new ModelProvider.ModelRequest(model, system, user, maxTokens, temperature, input));

            JsonNode output = Json.parseOrNull(response.content());
            if (output == null || !output.isObject()) {
                return new Result(null, 0, response.model(), response.inputTokens(), response.outputTokens(),
                        BigDecimal.ZERO, System.currentTimeMillis() - start, "SCHEMA_INVALID", "模型输出不是合法 JSON");
            }
            double confidence = output.hasNonNull("confidence") ? output.get("confidence").asDouble(0) : 1.0;
            BigDecimal cost = estimateCost(spec, response.inputTokens(), response.outputTokens());

            return new Result(output, confidence, response.model(),
                    response.inputTokens(), response.outputTokens(), cost,
                    System.currentTimeMillis() - start, null, null);
        } catch (ModelProvider.ModelException e) {
            return new Result(null, 0, null, 0, 0, BigDecimal.ZERO,
                    System.currentTimeMillis() - start, "MODEL_UNAVAILABLE", e.getMessage());
        } catch (RuntimeException e) {
            return new Result(null, 0, null, 0, 0, BigDecimal.ZERO,
                    System.currentTimeMillis() - start, "MODEL_ERROR", e.getMessage());
        }
    }

    private String withKnowledge(JsonNode spec, JsonNode input, String user) {
        JsonNode kb = spec.path("knowledge");
        String kbKey = kb.path("kbKey").asText("");
        if (knowledge == null || kbKey.isBlank()) return user;
        String query = kb.path("query").asText("");
        if (query.isBlank()) {
            StringBuilder sb = new StringBuilder();
            input.fields().forEachRemaining(e -> sb.append(e.getValue().asText("")).append(' '));
            query = sb.toString();
        }
        var hits = knowledge.retrieve(kbKey, query, kb.path("topK").asInt(5));
        if (hits.isEmpty()) return user;
        StringBuilder block = new StringBuilder("\n\n<knowledge>\n");
        int i = 1;
        for (var hit : hits) {
            block.append("[K").append(i++).append(" | ").append(hit.title()).append("] ")
                    .append(hit.text()).append("\n");
        }
        block.append("</knowledge>");
        return user + block;
    }

    String buildUser(String template, JsonNode input) {
        String rendered = template == null ? "" : template;
        if (input != null && input.isObject()) {
            var it = input.fields();
            while (it.hasNext()) {
                var e = it.next();
                String key = e.getKey();
                JsonNode value = e.getValue();
                String text = value.isTextual() ? value.asText() : Json.write(value);
                rendered = rendered.replace("{{" + key + "}}", text);
            }
        }
        rendered += "\n\n<data name=\"input\">\n" + Json.write(input == null ? Json.obj() : input) + "\n</data>";
        return rendered;
    }

    private BigDecimal estimateCost(JsonNode spec, int inputTokens, int outputTokens) {
        double in = spec.path("pricing").path("inputPerMillion").asDouble(0);
        double out = spec.path("pricing").path("outputPerMillion").asDouble(0);
        BigDecimal cost = BigDecimal.valueOf(inputTokens).multiply(BigDecimal.valueOf(in))
                .add(BigDecimal.valueOf(outputTokens).multiply(BigDecimal.valueOf(out)))
                .divide(BigDecimal.valueOf(1_000_000), 6, RoundingMode.HALF_UP);
        return cost;
    }
}
