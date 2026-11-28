package com.pipewise.engine.node;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.Json;
import com.pipewise.engine.*;
import com.pipewise.engine.entity.AgentRun;
import com.pipewise.engine.entity.AgentVersion;
import com.pipewise.engine.mapper.AgentRunMapper;
import com.pipewise.engine.mapper.AgentVersionMapper;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;

/**
 * AI 节点：只做事务内的准备工作（输入映射、调用记录、活动作业），
 * 真正的模型调用在事务外的活动通道执行（24 章）。
 */
@Component
public class AiAgentExecutor implements NodeExecutor {

    private final AgentVersionMapper versionMapper;
    private final AgentRunMapper runMapper;

    public AiAgentExecutor(AgentVersionMapper versionMapper, AgentRunMapper runMapper) {
        this.versionMapper = versionMapper;
        this.runMapper = runMapper;
    }

    @Override
    public String type() { return "ai_agent"; }

    @Override
    public StepResult enter(StepContext ctx) {
        String agentKey = ctx.cfgText("agentKey", null);
        if (agentKey == null) {
            return new StepResult.Incident("AI_AGENT_MISSING", "节点未配置 agentKey");
        }
        Integer version = Json.has(ctx.config(), "agentVersion") ? ctx.cfgInt("agentVersion", 0) : null;
        AgentVersion av = version == null || version <= 0
                ? versionMapper.latestPublished(agentKey)
                : versionMapper.findByKeyAndVersion(agentKey, version);
        if (av == null) {
            return new StepResult.Incident("AGENT_VERSION_MISSING", "找不到可用的 Agent 版本: " + agentKey);
        }

        ObjectNode input = Json.obj();
        JsonNode mapping = ctx.cfg("inputMapping");
        if (mapping != null && mapping.isObject()) {
            mapping.fields().forEachRemaining(e -> {
                Object value = ctx.eval(e.getValue().asText());
                input.set(e.getKey(), Json.valueToTree(value));
            });
        }

        AgentRun run = new AgentRun();
        run.setSource("flow");
        run.setAgentVersionId(av.getId());
        run.setInstanceId(ctx.instance.getId());
        run.setNodeInstanceId(ctx.nodeInstance.getId());
        run.setStatus("SCHEDULED");
        run.setInputJson(input);
        run.setCreatedAt(OffsetDateTime.now());
        runMapper.insert(run);

        ObjectNode payload = Json.obj();
        payload.put("runId", run.getId());
        payload.put("agentVersionId", av.getId());
        payload.put("nodeInstanceId", ctx.nodeInstance.getId());
        ctx.support.enqueue(EngineSupport.LANE_ACTIVITY, "RUN_ACTIVITY", ctx.instance.getId(), run.getId(), payload);

        ctx.support.audit(ctx.instance.getId(), "ai.scheduled", "system",
                Json.obj().put("runId", run.getId()).put("agent", agentKey));

        return StepResult.Waiting.activity();
    }
}
