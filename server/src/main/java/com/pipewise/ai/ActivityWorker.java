package com.pipewise.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.Json;
import com.pipewise.engine.EngineService;
import com.pipewise.engine.EngineSupport;
import com.pipewise.engine.entity.AgentRun;
import com.pipewise.engine.entity.AgentVersion;
import com.pipewise.engine.entity.Job;
import com.pipewise.engine.mapper.AgentRunMapper;
import com.pipewise.engine.mapper.AgentVersionMapper;
import com.pipewise.engine.mapper.JobMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** 活动通道：模型调用在事务外执行，结果以新事务回到引擎（24 章） */
@Component
public class ActivityWorker {

    private static final Logger log = LoggerFactory.getLogger(ActivityWorker.class);

    private final JobMapper jobMapper;
    private final AgentRunMapper runMapper;
    private final AgentVersionMapper versionMapper;
    private final AgentRuntime runtime;
    private final EngineService engine;
    private final com.pipewise.engine.WebhookService webhookService;
    private final java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder()
            .connectTimeout(java.time.Duration.ofSeconds(5)).build();
    private final String workerId = "activity-" + UUID.randomUUID().toString().substring(0, 8);

    @Value("${pipewise.worker.enabled:true}")
    private boolean enabled;

    public ActivityWorker(JobMapper jobMapper, AgentRunMapper runMapper,
                          AgentVersionMapper versionMapper, AgentRuntime runtime, EngineService engine,
                          com.pipewise.engine.WebhookService webhookService) {
        this.jobMapper = jobMapper;
        this.runMapper = runMapper;
        this.versionMapper = versionMapper;
        this.runtime = runtime;
        this.engine = engine;
        this.webhookService = webhookService;
    }

    @Scheduled(fixedDelayString = "${pipewise.worker.activity-poll-ms:100}")
    public void tick() {
        if (!enabled) return;
        List<Long> ids = jobMapper.pickIds(EngineSupport.LANE_ACTIVITY, 4);
        if (ids.isEmpty()) return;
        jobMapper.markRunning(ids, workerId);

        for (Long id : ids) {
            Job job = jobMapper.selectById(id);
            if (job == null) continue;
            runJob(job);
        }
    }

    /** 单步执行一个已领取的活动作业（供 Worker 与测试共用） */
    public void runJob(Job job) {
        try {
            if ("RUN_HTTP".equals(job.getJobType())) {
                executeHttp(job);
            } else {
                execute(job);
            }
            jobMapper.markDone(job.getId());
        } catch (Exception e) {
            log.warn("activity job {} failed: {}", job.getId(), e.getMessage());
            jobMapper.markFailed(job.getId(), e.getMessage());
            Job after = jobMapper.selectById(job.getId());
            if (after != null && "DEAD".equals(after.getStatus())) {
                failNode(after, "MODEL_UNAVAILABLE");
            }
        }
    }

    /** 服务节点：HTTP 调用同样在事务外执行 */
    private void executeHttp(Job job) {
        var payload = job.getPayload();
        long nodeInstanceId = payload.path("nodeInstanceId").asLong();
        String url = payload.path("url").asText("");
        try {
            webhookService.assertSafeUrl(url);
            java.net.http.HttpRequest.Builder builder = java.net.http.HttpRequest.newBuilder(java.net.URI.create(url))
                    .timeout(java.time.Duration.ofMillis(payload.path("timeoutMs").asLong(10000)))
                    .header("Content-Type", "application/json");
            var headers = payload.path("headers");
            if (headers.isObject()) headers.fields().forEachRemaining(e -> builder.header(e.getKey(), e.getValue().asText()));

            String method = payload.path("method").asText("GET");
            if ("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method)) {
                builder.method(method, java.net.http.HttpRequest.BodyPublishers.ofString(payload.path("body").asText("{}")));
            } else {
                builder.GET();
            }
            var response = http.send(builder.build(), java.net.http.HttpResponse.BodyHandlers.ofString());
            com.fasterxml.jackson.databind.JsonNode body = Json.parseOrNull(response.body());
            com.fasterxml.jackson.databind.node.ObjectNode output = Json.obj();
            output.put("status", response.statusCode());
            output.set("body", body == null ? Json.valueToTree(response.body()) : body);
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                engine.completeService(nodeInstanceId, output, null);
            } else {
                engine.completeService(nodeInstanceId, output, "HTTP_" + response.statusCode());
            }
        } catch (Exception e) {
            engine.completeService(nodeInstanceId, null, "HTTP_FAILED: " + e.getMessage());
        }
    }

    private void execute(Job job) {
        JsonNode payload = job.getPayload();
        long runId = payload.path("runId").asLong();
        long nodeInstanceId = payload.path("nodeInstanceId").asLong();

        AgentRun run = runMapper.selectById(runId);
        if (run == null) return;
        AgentVersion version = versionMapper.selectById(run.getAgentVersionId());
        if (version == null) {
            engine.completeAi(nodeInstanceId, null, "AGENT_VERSION_MISSING");
            return;
        }

        AgentRuntime.Result result = runtime.run(version.getSpec(), run.getInputJson());

        run.setStatus(result.ok() ? "SUCCEEDED" : "FAILED");
        run.setOutputJson(result.output());
        run.setModel(result.model());
        run.setConfidence(BigDecimal.valueOf(result.confidence()));
        run.setInputTokens(result.inputTokens());
        run.setOutputTokens(result.outputTokens());
        run.setCost(result.cost());
        run.setLatencyMs((int) result.latencyMs());
        run.setErrorCode(result.errorCode());
        run.setErrorDetail(result.errorDetail());
        runMapper.updateById(run);

        engine.completeAi(nodeInstanceId, result.output(), result.ok() ? null : result.errorCode());
    }

    private void failNode(Job job, String code) {
        JsonNode payload = job.getPayload();
        long nodeInstanceId = payload.path("nodeInstanceId").asLong();
        long runId = payload.path("runId").asLong();
        AgentRun run = runMapper.selectById(runId);
        if (run != null) {
            run.setStatus("FAILED");
            run.setErrorCode(code);
            runMapper.updateById(run);
        }
        engine.completeAi(nodeInstanceId, null, code);
    }
}
