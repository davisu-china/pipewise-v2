package com.pipewise.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.Json;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** OpenAI 兼容协议的供应商（多数国内模型服务都提供兼容接口） */
@Component
@ConditionalOnProperty(name = "pipewise.ai.provider", havingValue = "openai-compatible")
public class OpenAiCompatibleProvider implements ModelProvider {

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Value("${pipewise.ai.base-url:}")
    private String baseUrl;

    @Value("${pipewise.ai.api-key:}")
    private String apiKey;

    @Value("${pipewise.ai.model:}")
    private String defaultModel;

    @Override
    public String name() { return "openai-compatible"; }

    @Override
    public ModelResponse complete(ModelRequest request) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new ModelException("未配置模型服务地址（PW_AI_BASE_URL）", false);
        }
        String model = request.model() == null || request.model().isBlank() ? defaultModel : request.model();

        ObjectNode body = Json.obj();
        body.put("model", model);
        body.put("temperature", request.temperature());
        body.put("max_tokens", request.maxOutputTokens());
        body.putObject("response_format").put("type", "json_object");
        ArrayNode messages = body.putArray("messages");
        messages.add(Json.obj().put("role", "system").put("content", request.system()));
        messages.add(Json.obj().put("role", "user").put("content", request.user()));

        try {
            HttpRequest http = HttpRequest.newBuilder(URI.create(baseUrl.replaceAll("/+$", "") + "/chat/completions"))
                    .timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(Json.write(body)))
                    .build();
            HttpResponse<String> response = client.send(http, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 429 || response.statusCode() >= 500) {
                throw new ModelException("模型服务返回 " + response.statusCode(), true);
            }
            if (response.statusCode() >= 400) {
                throw new ModelException("模型服务拒绝请求：" + response.statusCode() + " " + response.body(), false);
            }
            JsonNode json = Json.parse(response.body());
            String content = json.path("choices").path(0).path("message").path("content").asText(null);
            if (content == null) throw new ModelException("模型响应缺少内容", true);

            int inputTokens = json.path("usage").path("prompt_tokens").asInt(0);
            int outputTokens = json.path("usage").path("completion_tokens").asInt(0);
            return new ModelResponse(content, inputTokens, outputTokens, model);
        } catch (ModelException e) {
            throw e;
        } catch (Exception e) {
            throw new ModelException("调用模型失败: " + e.getMessage(), true);
        }
    }
}
