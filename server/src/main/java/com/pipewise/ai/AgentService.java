package com.pipewise.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.DefinitionService;
import com.pipewise.engine.entity.Agent;
import com.pipewise.engine.entity.AgentRun;
import com.pipewise.engine.entity.AgentVersion;
import com.pipewise.engine.mapper.AgentMapper;
import com.pipewise.engine.mapper.AgentRunMapper;
import com.pipewise.engine.mapper.AgentVersionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class AgentService {

    private final AgentMapper agentMapper;
    private final AgentVersionMapper versionMapper;
    private final AgentRunMapper runMapper;
    private final AgentRuntime runtime;
    private final EvalService evalService;

    public AgentService(AgentMapper agentMapper, AgentVersionMapper versionMapper,
                        AgentRunMapper runMapper, AgentRuntime runtime, EvalService evalService) {
        this.agentMapper = agentMapper;
        this.versionMapper = versionMapper;
        this.runMapper = runMapper;
        this.runtime = runtime;
        this.evalService = evalService;
    }

    public List<Agent> list() {
        return agentMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Agent>()
                .orderByDesc("updated_at"));
    }

    public Agent get(String key) {
        Agent agent = agentMapper.findByKey(key);
        if (agent == null) throw ApiException.notFound("Agent " + key);
        return agent;
    }

    public List<AgentVersion> versions(String key) {
        Agent agent = get(key);
        return versionMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<AgentVersion>()
                .eq("agent_id", agent.getId()).orderByDesc("version"));
    }

    @Transactional
    public Agent create(String key, String name, String type, String description, JsonNode spec) {
        if (agentMapper.findByKey(key) != null) throw ApiException.conflict("AGENT_EXISTS", "Agent 已存在: " + key);
        Agent agent = new Agent();
        agent.setKey(key);
        agent.setName(name == null ? key : name);
        agent.setType(type == null ? "assess" : type);
        agent.setDescription(description);
        agent.setDraftSpec(spec == null ? defaultSpec(name) : spec);
        agent.setDraftRev(0);
        agent.setCreatedAt(OffsetDateTime.now());
        agent.setUpdatedAt(OffsetDateTime.now());
        agentMapper.insert(agent);
        return agent;
    }

    @Transactional
    public Agent saveDraft(String key, JsonNode spec, int draftRev) {
        Agent agent = get(key);
        if (agent.getDraftRev() != draftRev) {
            throw ApiException.conflict("DRAFT_CONFLICT", "草稿已被他人修改（当前版本 " + agent.getDraftRev() + "）");
        }
        if (spec != null) agent.setDraftSpec(spec);
        agent.setDraftRev(agent.getDraftRev() + 1);
        agent.setUpdatedAt(OffsetDateTime.now());
        agentMapper.updateById(agent);
        return agent;
    }

    @Transactional
    public AgentVersion publish(String key, String by, boolean waive, String waiveReason) {
        Agent agent = get(key);

        String gateStatus = "UNEVALUATED";
        boolean gateEnabled = agent.getDraftSpec().path("gate").path("enabled").asBoolean(true);
        if (gateEnabled) {
            com.pipewise.engine.entity.EvalRun run = evalService.latestForDraft(key);
            if (run == null) {
                throw ApiException.invalid("GATE_NOT_EVALUATED",
                        "当前草稿还没有评测结果，先跑一次评测再发布（或由管理员豁免）", null);
            }
            boolean passed = run.getGateResult() != null && run.getGateResult().path("passed").asBoolean();
            if (passed) {
                gateStatus = "PASSED";
            } else if (waive) {
                if (waiveReason == null || waiveReason.isBlank()) {
                    throw ApiException.badRequest("豁免必须填写原因");
                }
                gateStatus = "WAIVED";
            } else {
                throw ApiException.invalid("GATE_NOT_PASSED", "评测未通过门禁，不能发布",
                        run.getGateResult());
            }
        }
        int last = versionMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<AgentVersion>()
                        .eq("agent_id", agent.getId()).orderByDesc("version"))
                .stream().mapToInt(AgentVersion::getVersion).max().orElse(0);

        AgentVersion version = new AgentVersion();
        version.setAgentId(agent.getId());
        version.setVersion(last + 1);
        version.setSpec(agent.getDraftSpec());
        version.setContentHash(DefinitionService.sha256(Json.write(agent.getDraftSpec())));
        version.setStatus("PUBLISHED");
        version.setGateStatus(gateStatus);
        version.setWaiveReason(waive ? waiveReason : null);
        version.setCreatedBy(by == null ? "system" : by);
        versionMapper.insert(version);
        return version;
    }

    /** 测试台：直接跑草稿，不写流程 */
    public AgentRuntime.Result test(String key, JsonNode input) {
        Agent agent = get(key);
        AgentRuntime.Result result = runtime.run(agent.getDraftSpec(), input == null ? Json.obj() : input);

        AgentRun run = new AgentRun();
        run.setSource("playground");
        run.setStatus(result.ok() ? "SUCCEEDED" : "FAILED");
        run.setInputJson(input == null ? Json.obj() : input);
        run.setOutputJson(result.output());
        run.setModel(result.model());
        run.setConfidence(java.math.BigDecimal.valueOf(result.confidence()));
        run.setInputTokens(result.inputTokens());
        run.setOutputTokens(result.outputTokens());
        run.setCost(result.cost());
        run.setLatencyMs((int) result.latencyMs());
        run.setErrorCode(result.errorCode());
        run.setErrorDetail(result.errorDetail());
        run.setCreatedAt(OffsetDateTime.now());
        runMapper.insert(run);
        return result;
    }

    private JsonNode defaultSpec(String name) {
        ObjectNode spec = Json.obj();
        spec.put("systemPrompt", "你是一名严谨的业务助手，只依据给定材料作答。");
        spec.put("userTemplate", "请分析以下内容并给出结构化结果。");
        ObjectNode model = spec.putObject("modelPolicy");
        model.put("primary", "mock-large");
        model.put("temperature", 0);
        model.put("maxOutputTokens", 2000);
        spec.putObject("confidence").put("suggestedThreshold", 0.7);
        spec.put("name", name);
        return spec;
    }
}
