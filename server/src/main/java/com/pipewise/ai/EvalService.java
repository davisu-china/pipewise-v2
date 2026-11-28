package com.pipewise.ai;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.DefinitionService;
import com.pipewise.engine.entity.*;
import com.pipewise.engine.mapper.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;

/** 评测运行与发布门禁（12 章） */
@Service
public class EvalService {

    private final AgentMapper agentMapper;
    private final EvalDatasetMapper datasetMapper;
    private final EvalCaseMapper caseMapper;
    private final EvalRunMapper runMapper;
    private final EvalResultMapper resultMapper;
    private final AgentRuntime runtime;
    private final EvalEvaluator evaluator;
    private final AgentRunMapper agentRunMapper;

    public EvalService(AgentMapper agentMapper, EvalDatasetMapper datasetMapper, EvalCaseMapper caseMapper,
                       EvalRunMapper runMapper, EvalResultMapper resultMapper, AgentRuntime runtime,
                       EvalEvaluator evaluator, AgentRunMapper agentRunMapper) {
        this.agentMapper = agentMapper;
        this.datasetMapper = datasetMapper;
        this.caseMapper = caseMapper;
        this.runMapper = runMapper;
        this.resultMapper = resultMapper;
        this.runtime = runtime;
        this.evaluator = evaluator;
        this.agentRunMapper = agentRunMapper;
    }

    public List<EvalDataset> datasets(String agentKey) {
        return datasetMapper.selectList(new QueryWrapper<EvalDataset>()
                .eq("agent_key", agentKey).orderByDesc("id"));
    }

    @Transactional
    public EvalDataset createDataset(String agentKey, String name) {
        requireAgent(agentKey);
        EvalDataset dataset = new EvalDataset();
        dataset.setAgentKey(agentKey);
        dataset.setName(name == null ? "评测集" : name);
        dataset.setCreatedAt(OffsetDateTime.now());
        datasetMapper.insert(dataset);
        return dataset;
    }

    public List<EvalCase> cases(Long datasetId) {
        return caseMapper.selectList(new QueryWrapper<EvalCase>()
                .eq("dataset_id", datasetId).orderByAsc("id"));
    }

    @Transactional
    public EvalCase addCase(Long datasetId, JsonNode input, JsonNode expected, String source) {
        if (datasetMapper.selectById(datasetId) == null) throw ApiException.notFound("评测集");
        EvalCase c = new EvalCase();
        c.setDatasetId(datasetId);
        c.setInputJson(input == null ? Json.obj() : input);
        c.setExpectedJson(expected == null ? Json.obj() : expected);
        c.setSource(source == null ? "manual" : source);
        c.setCreatedAt(OffsetDateTime.now());
        caseMapper.insert(c);
        return c;
    }

    public List<EvalRun> runs(String agentKey) {
        return runMapper.selectList(new QueryWrapper<EvalRun>()
                .eq("agent_key", agentKey).orderByDesc("id").last("LIMIT 20"));
    }

    public EvalRun runDetail(Long runId) {
        EvalRun run = runMapper.selectById(runId);
        if (run == null) throw ApiException.notFound("评测运行");
        return run;
    }

    public List<EvalResult> results(Long runId) {
        return resultMapper.selectList(new QueryWrapper<EvalResult>()
                .eq("run_id", runId).orderByAsc("id"));
    }

    /** 同步跑完一个评测集：规模小、Mock 很快；接真实模型时可移到后台通道 */
    @Transactional
    public EvalRun run(String agentKey, Long datasetId, String by) {
        Agent agent = requireAgent(agentKey);
        EvalDataset dataset = datasetMapper.selectById(datasetId);
        if (dataset == null) throw ApiException.notFound("评测集");
        List<EvalCase> cases = cases(datasetId);
        if (cases.isEmpty()) throw ApiException.invalid("DATASET_EMPTY", "评测集里没有样本", null);

        EvalRun run = new EvalRun();
        run.setAgentKey(agentKey);
        run.setSpec(agent.getDraftSpec());
        run.setSpecHash(DefinitionService.sha256(Json.write(agent.getDraftSpec())));
        run.setDatasetId(datasetId);
        run.setStatus("RUNNING");
        run.setTotal(cases.size());
        run.setDone(0);
        run.setCreatedBy(by == null ? "system" : by);
        run.setCreatedAt(OffsetDateTime.now());
        runMapper.insert(run);

        int passed = 0;
        long totalLatency = 0;
        for (EvalCase c : cases) {
            AgentRuntime.Result result = runtime.run(agent.getDraftSpec(), c.getInputJson());
            EvalEvaluator.Score score = evaluator.evaluate(c.getExpectedJson(), result.output());

            EvalResult row = new EvalResult();
            row.setRunId(run.getId());
            row.setCaseId(c.getId());
            row.setStatus(result.ok() ? "SUCCEEDED" : "FAILED");
            row.setOutputJson(result.output());
            row.setScores(score.detail());
            row.setPassed(result.ok() && score.passed());
            row.setLatencyMs((int) result.latencyMs());
            row.setError(result.errorDetail());
            resultMapper.insert(row);

            if (Boolean.TRUE.equals(row.getPassed())) passed++;
            totalLatency += result.latencyMs();
        }

        double passRate = (double) passed / cases.size();
        ObjectNode metrics = Json.obj();
        metrics.put("total", cases.size());
        metrics.put("passed", passed);
        metrics.put("passRate", BigDecimal.valueOf(passRate).setScale(4, RoundingMode.HALF_UP).doubleValue());
        metrics.put("avgLatencyMs", cases.isEmpty() ? 0 : totalLatency / cases.size());

        double minPassRate = agent.getDraftSpec().path("gate").path("minPassRate").asDouble(0.8);
        int minCases = agent.getDraftSpec().path("gate").path("minCases").asInt(3);
        ObjectNode gate = Json.obj();
        boolean enough = cases.size() >= minCases;
        boolean okRate = passRate >= minPassRate;
        gate.put("passed", enough && okRate);
        gate.put("minPassRate", minPassRate);
        gate.put("actualPassRate", metrics.get("passRate").asDouble());
        gate.put("minCases", minCases);
        gate.put("cases", cases.size());
        if (!enough) gate.put("reason", "样本不足：至少需要 " + minCases + " 条");
        else if (!okRate) gate.put("reason", "通过率低于门禁 " + minPassRate);

        run.setMetrics(metrics);
        run.setGateResult(gate);
        run.setDone(cases.size());
        run.setStatus("COMPLETED");
        run.setEndedAt(OffsetDateTime.now());
        runMapper.updateById(run);
        return run;
    }

    /** 当前草稿对应的最近一次评测（内容哈希一致才算数） */
    public EvalRun latestForDraft(String agentKey) {
        Agent agent = requireAgent(agentKey);
        String hash = DefinitionService.sha256(Json.write(agent.getDraftSpec()));
        return runMapper.selectOne(new QueryWrapper<EvalRun>()
                .eq("agent_key", agentKey).eq("spec_hash", hash)
                .eq("status", "COMPLETED").orderByDesc("id").last("LIMIT 1"));
    }

    public Agent requireAgent(String key) {
        Agent agent = agentMapper.findByKey(key);
        if (agent == null) throw ApiException.notFound("Agent " + key);
        return agent;
    }
}
