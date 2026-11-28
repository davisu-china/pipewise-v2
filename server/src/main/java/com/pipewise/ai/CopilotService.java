package com.pipewise.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.DefinitionValidator;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 流程 Copilot（14 章）：自然语言 → 流程草稿。
 * 产物永远是草稿：不发布、不创建实例。
 * mock 模式下用启发式模板，接真实模型时走模型网关。
 */
@Service
public class CopilotService {

    private final ModelProvider provider;
    private final AgentRuntime runtime;
    private final DefinitionValidator validator;

    public CopilotService(ModelProvider provider, AgentRuntime runtime, DefinitionValidator validator) {
        this.provider = provider;
        this.runtime = runtime;
        this.validator = validator;
    }

    public record Result(JsonNode schema, List<String> errors, String source) {}

    public Result generate(String description) {
        if (description == null || description.isBlank()) {
            throw ApiException.badRequest("请描述想要的流程");
        }
        if ("mock".equals(provider.name())) {
            JsonNode schema = heuristic(description);
            return new Result(schema, validator.validate(schema), "template");
        }
        return fromModel(description);
    }

    private Result fromModel(String description) {
        ObjectNode spec = Json.obj();
        spec.put("systemPrompt", """
                你是流程设计器助手。根据用户描述输出一个流程草稿 JSON，字段包括：
                schemaVersion="2"、key、name、variables[]、nodes[]、edges[]。
                节点类型只能是 start / approval / form / ai_agent / exclusive_gateway / assign / end。
                审批节点 config.assignees 用于占位（如 "role:待指定"），边要用 on 表示结局，网关边用 condition。
                只输出 JSON。""");
        spec.put("userTemplate", description);
        spec.set("modelPolicy", Json.obj().put("primary", "mock-large").put("temperature", 0));

        AgentRuntime.Result first = runtime.run(spec, Json.obj());
        List<String> errors = new ArrayList<>();
        if (!first.ok() || first.output() == null) {
            throw ApiException.invalid("COPILOT_FAILED", "模型未能生成流程", first.errorDetail());
        }
        JsonNode schema = normalize(first.output());
        errors.addAll(validator.validate(schema));

        if (!errors.isEmpty()) {
            spec.put("userTemplate", description + "\n\n上一版草稿有以下问题，请只修复它们并输出完整 JSON：\n"
                    + String.join("\n", errors) + "\n\n上一版：" + Json.write(schema));
            AgentRuntime.Result second = runtime.run(spec, Json.obj());
            if (second.ok() && second.output() != null) {
                schema = normalize(second.output());
                errors = new ArrayList<>(validator.validate(schema));
            }
        }
        return new Result(schema, errors, "model");
    }

    private JsonNode normalize(JsonNode raw) {
        ObjectNode schema = raw.isObject() ? ((ObjectNode) raw).deepCopy() : Json.obj();
        schema.putIfAbsent("schemaVersion", Json.valueToTree("2"));
        return schema;
    }

    /** mock 模式：按关键词生成一个合规草稿，方便本地演示与测试 */
    JsonNode heuristic(String description) {
        String key = "copilot_" + Math.abs(description.hashCode() % 100000);
        ObjectNode flow = Json.obj();
        flow.put("schemaVersion", "2");
        flow.put("key", key);
        flow.put("name", description.length() > 24 ? description.substring(0, 24) : description);
        flow.set("settings", Json.obj().put("maxSteps", 500).put("maxNodeActivations", 20));
        flow.set("variables", Json.arr().add(Json.obj().put("name", "amount").put("type", "number")));

        var nodes = Json.arr();
        var edges = Json.arr();
        nodes.add(Json.obj().put("id", "start").put("type", "start").put("name", "发起"));

        String previous = "start";
        boolean hasAi = description.contains("AI") || description.contains("评估") || description.contains("风险");
        if (hasAi) {
            ObjectNode aiConfig = Json.obj();
            aiConfig.put("agentKey", "risk");
            aiConfig.put("confidenceThreshold", 0.7);
            aiConfig.set("inputMapping", Json.obj().put("amount", "ctx.amount"));
            aiConfig.set("outputMapping", Json.obj().put("risk", "output"));
            ObjectNode aiNode = Json.obj();
            aiNode.put("id", "ai");
            aiNode.put("type", "ai_agent");
            aiNode.put("name", "AI 评估");
            aiNode.set("config", aiConfig);
            nodes.add(aiNode);
            edges.add(Json.obj().put("id", "e1").put("from", "start").put("to", "ai"));
            previous = "ai";
        }
        ObjectNode approveConfig = Json.obj();
        approveConfig.set("assignees", Json.arr().add("initiator"));
        ObjectNode approveNode = Json.obj();
        approveNode.put("id", "approve");
        approveNode.put("type", "approval");
        approveNode.put("name", "主管审批");
        approveNode.set("config", approveConfig);
        nodes.add(approveNode);
        edges.add(Json.obj().put("id", "e2").put("from", previous).put("to", "approve").put("on", "ok"));
        nodes.add(Json.obj().put("id", "end").put("type", "end").put("name", "结束"));
        edges.add(Json.obj().put("id", "e3").put("from", "approve").put("to", "end").put("on", "approve"));

        flow.set("nodes", nodes);
        flow.set("edges", edges);
        return flow;
    }
}
