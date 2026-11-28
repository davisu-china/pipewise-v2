package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.*;
import com.pipewise.engine.mapper.*;
import com.pipewise.engine.node.NodeExecutor;
import com.pipewise.model.FlowDefinition;
import com.pipewise.model.FlowDefinition.EdgeDef;
import com.pipewise.model.FlowDefinition.NodeDef;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 执行内核：一次作业 = 一次令牌激活。
 * 事务内只做数据库操作；外部调用一律走活动通道（23 / 24 章）。
 */
@Service
public class EngineService {

    public static final List<String> LANES = List.of(EngineSupport.LANE_ENGINE, EngineSupport.LANE_ACTIVITY);

    private final InstanceMapper instanceMapper;
    private final TokenMapper tokenMapper;
    private final JobMapper jobMapper;
    private final NodeInstanceMapper nodeInstanceMapper;
    private final JoinScopeMapper scopeMapper;
    private final TaskMapper taskMapper;
    private final SignSessionMapper sessionMapper;
    private final EngineSupport support;
    private final Map<String, NodeExecutor> executors;

    public EngineService(InstanceMapper instanceMapper, TokenMapper tokenMapper, JobMapper jobMapper,
                         NodeInstanceMapper nodeInstanceMapper, JoinScopeMapper scopeMapper,
                         TaskMapper taskMapper, SignSessionMapper sessionMapper,
                         EngineSupport support, List<NodeExecutor> executorList) {
        this.instanceMapper = instanceMapper;
        this.tokenMapper = tokenMapper;
        this.jobMapper = jobMapper;
        this.nodeInstanceMapper = nodeInstanceMapper;
        this.scopeMapper = scopeMapper;
        this.taskMapper = taskMapper;
        this.sessionMapper = sessionMapper;
        this.support = support;
        this.executors = executorList.stream().collect(Collectors.toMap(NodeExecutor::type, Function.identity()));
    }

    // ------------------------------------------------------------------ 启动

    @Transactional
    public void start(Instance instance, FlowDefinition flow, Map<String, JsonNode> input) {
        Map<String, JsonNode> vars = new LinkedHashMap<>();
        if (flow.variables() != null) {
            for (FlowDefinition.VariableDef v : flow.variables()) {
                if (v.defaultValue() != null) vars.put(v.name(), v.defaultValue());
            }
        }
        vars.putAll(input);
        support.applyPatch(instance.getId(), vars, null, instance.getInitiator());

        if (flow.variables() != null) {
            for (FlowDefinition.VariableDef v : flow.variables()) {
                if (Boolean.TRUE.equals(v.required()) && (vars.get(v.name()) == null || vars.get(v.name()).isNull())) {
                    throw ApiException.invalid("VARIABLE_REQUIRED", "缺少必填变量: " + v.name(), v.name());
                }
            }
        }

        NodeDef start = flow.nodes().stream().filter(n -> "start".equals(n.type())).findFirst()
                .orElseThrow(() -> ApiException.invalid("DEFINITION_INVALID", "流程缺少 start 节点", null));

        Token token = new Token();
        token.setInstanceId(instance.getId());
        token.setNodeId(start.id());
        token.setStatus("ACTIVE");
        token.setRound(instance.getRound());
        token.setCreatedAt(OffsetDateTime.now());
        tokenMapper.insert(token);
        support.enqueue(EngineSupport.LANE_ENGINE, "ACTIVATE_TOKEN", instance.getId(), token.getId(), Json.obj());
        support.audit(instance.getId(), "instance.started", instance.getInitiator(), Json.obj());
    }

    // ------------------------------------------------------------------ 作业处理

    @Transactional
    public void process(Job job) {
        Instance instance = instanceMapper.selectForUpdate(job.getInstanceId());
        if (instance == null) return;
        if (isTerminal(instance.getStatus())) return;

        if ("TIMER_FIRE".equals(job.getJobType())) {
            resumeNode(job.getRefId(), "ok", null, null, "timer");
            return;
        }

        Token token = tokenMapper.selectForUpdate(job.getRefId());
        if (token == null || !"ACTIVE".equals(token.getStatus())) return;

        FlowDefinition flow = support.snapshot(instance.getVersionId());
        NodeDef node = flow.node(token.getNodeId());
        if (node == null) {
            support.incident(instance.getId(), null, job.getId(), "NODE_MISSING", support.detail("nodeId", token.getNodeId()));
            return;
        }

        if (nodeInstanceMapper.countActivations(instance.getId(), node.id()) >= flow.maxNodeActivations()) {
            support.incident(instance.getId(), null, job.getId(), "STEP_LIMIT",
                    support.detail("nodeId", node.id()));
            return;
        }
        if (instance.getStepCount() >= flow.maxSteps()) {
            support.incident(instance.getId(), null, job.getId(), "STEP_LIMIT", support.detail("steps", "max"));
            return;
        }

        if ("parallel_gateway".equals(node.type()) && "join".equalsIgnoreCase(
                Json.text(node.config(), "direction", ""))) {
            handleJoin(instance, flow, node, token);
            return;
        }

        instance.setStepCount(instance.getStepCount() + 1);
        instanceMapper.updateById(instance);

        NodeInstance ni = support.newNodeInstance(instance, token, node);
        StepContext ctx = new StepContext(instance, flow, node, ni, token,
                support.env(instance, support.loadVariables(instance.getId())), support);

        NodeExecutor executor = executors.get(node.type());
        if (executor == null) {
            support.incident(instance.getId(), ni.getId(), job.getId(), "NODE_NOT_SUPPORTED",
                    support.detail("type", node.type()));
            return;
        }

        StepResult result = executor.enter(ctx);
        apply(instance, flow, node, token, ni, result);
    }

    private void apply(Instance instance, FlowDefinition flow, NodeDef node, Token token,
                       NodeInstance ni, StepResult result) {
        if (result instanceof StepResult.Completed done) {
            if (done.patch() != null && !done.patch().isEmpty()) {
                support.applyPatch(instance.getId(), done.patch(), node.id(), "system");
            }
            support.completeNode(ni, done.outcome(), done.output());
            consume(token);
            support.audit(instance.getId(), "node.completed", "system",
                    Json.obj().put("nodeId", node.id()).put("outcome", done.outcome()));
            finishOrAdvance(instance, flow, node, done.outcome(), token.getScopeId(), token.getId());
        } else if (result instanceof StepResult.Waiting waiting) {
            support.markWaiting(ni, waiting.waitKind());
            token.setStatus("WAITING");
            tokenMapper.updateById(token);
        } else if (result instanceof StepResult.Incident incident) {
            support.incident(instance.getId(), ni.getId(), null, incident.type(),
                    Json.obj().put("detail", incident.detail()));
        }
    }

    private void finishOrAdvance(Instance instance, FlowDefinition flow, NodeDef node,
                                 String outcome, Long parentScopeId, Long parentTokenId) {
        if ("end".equals(node.type())) {
            maybeComplete(instance, node);
            return;
        }
        advance(instance, flow, node, outcome, parentScopeId, parentTokenId);
    }

    private void advance(Instance instance, FlowDefinition flow, NodeDef node, String outcome,
                         Long parentScopeId, Long parentTokenId) {
        Map<String, JsonNode> vars = support.loadVariables(instance.getId());
        Map<String, Object> env = support.env(instance, vars);
        EdgeSelector.Decision decision = EdgeSelector.select(flow, node, outcome,
                condition -> condition == null || condition.isBlank()
                        ? false
                        : support.expressions().evalBoolean(condition, env));

        if (decision.failed()) {
            handleNoEdge(instance, node, outcome, decision.error(), parentTokenId);
            return;
        }

        List<EdgeDef> edges = decision.edges();
        Long scopeId = parentScopeId;
        boolean isFork = "parallel_gateway".equals(node.type())
                && !"join".equalsIgnoreCase(Json.text(node.config(), "direction", "fork"));
        if (isFork) {
            String joinId = Json.text(node.config(), "pairedJoin", null);
            if (joinId == null) {
                support.incident(instance.getId(), null, null, "GATEWAY_NOT_PAIRED",
                        support.detail("nodeId", node.id()));
                return;
            }
            JoinScope scope = new JoinScope();
            scope.setInstanceId(instance.getId());
            scope.setForkNodeId(node.id());
            scope.setJoinNodeId(joinId);
            scope.setParentScopeId(parentScopeId);
            scope.setExpected(edges.size());
            scope.setArrived(0);
            scope.setStatus("OPEN");
            scope.setCreatedAt(OffsetDateTime.now());
            scopeMapper.insert(scope);
            scopeId = scope.getId();
        }

        for (EdgeDef edge : edges) {
            if (edge.to() == null || edge.to().isBlank()) continue;
            Token next = new Token();
            next.setInstanceId(instance.getId());
            next.setNodeId(edge.to());
            next.setStatus("ACTIVE");
            next.setParentTokenId(parentTokenId);
            next.setScopeId(scopeId);
            next.setBranchKey(edge.id());
            next.setRound(instance.getRound());
            next.setCreatedAt(OffsetDateTime.now());
            tokenMapper.insert(next);
            support.enqueue(EngineSupport.LANE_ENGINE, "ACTIVATE_TOKEN", instance.getId(), next.getId(), Json.obj());
        }
    }

    private void handleNoEdge(Instance instance, NodeDef node, String outcome, String error, Long tokenId) {
        if ("approval".equals(node.type()) && "reject".equals(outcome)) {
            String strategy = Json.text(node.config(), "rejectStrategy", "terminate");
            if ("to_start".equalsIgnoreCase(strategy)) {
                restartFromStart(instance);
                return;
            }
            terminate(instance, "rejected", "system", "审批否决，按策略终止");
            return;
        }
        support.incident(instance.getId(), null, null,
                error.startsWith("NO_OUTGOING_EDGE") ? "NO_OUTGOING_EDGE" : "NO_MATCHING_EDGE",
                Json.obj().put("nodeId", node.id()).put("outcome", outcome).put("error", error));
    }

    private void restartFromStart(Instance instance) {
        tokenMapper.consumeAll(instance.getId());
        taskMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Task>()
                        .eq("instance_id", instance.getId()).eq("status", "CREATED"))
                .forEach(t -> taskMapper.cancelByNode(t.getNodeInstanceId()));

        instance.setRound(instance.getRound() + 1);
        instanceMapper.updateById(instance);

        FlowDefinition flow = support.snapshot(instance.getVersionId());
        NodeDef start = flow.nodes().stream().filter(n -> "start".equals(n.type())).findFirst().orElse(null);
        if (start == null) return;

        Token token = new Token();
        token.setInstanceId(instance.getId());
        token.setNodeId(start.id());
        token.setStatus("ACTIVE");
        token.setRound(instance.getRound());
        token.setCreatedAt(OffsetDateTime.now());
        tokenMapper.insert(token);
        support.enqueue(EngineSupport.LANE_ENGINE, "ACTIVATE_TOKEN", instance.getId(), token.getId(), Json.obj());
        support.audit(instance.getId(), "instance.restarted", "system", Json.obj().put("round", instance.getRound()));
    }

    // ------------------------------------------------------------------ 汇聚

    private void handleJoin(Instance instance, FlowDefinition flow, NodeDef node, Token token) {
        Long scopeId = token.getScopeId();
        if (scopeId == null) {
            support.incident(instance.getId(), null, null, "JOIN_WITHOUT_SCOPE", support.detail("nodeId", node.id()));
            return;
        }
        JoinScope scope = scopeMapper.selectForUpdate(scopeId);
        if (scope == null) {
            support.incident(instance.getId(), null, null, "SCOPE_MISSING", support.detail("scopeId", methodName(scopeId)));
            return;
        }

        token.setStatus("WAITING");
        tokenMapper.updateById(token);
        scope.setArrived(scope.getArrived() + 1);

        if (scope.getArrived() < scope.getExpected()) {
            scopeMapper.updateById(scope);
            return;
        }

        scope.setStatus("JOINED");
        scopeMapper.updateById(scope);
        tokenMapper.consumeScope(scopeId);

        instance.setStepCount(instance.getStepCount() + 1);
        instanceMapper.updateById(instance);
        support.audit(instance.getId(), "gateway.joined", "system", Json.obj().put("nodeId", node.id()));

        advance(instance, flow, node, "ok", scope.getParentScopeId(), token.getId());
    }

    private String methodName(Long id) {
        return String.valueOf(id);
    }

    // ------------------------------------------------------------------ 恢复

    /** 任务完成 / AI 复核 / 活动返回后恢复节点并推进 */
    @Transactional
    public void resumeNode(Long nodeInstanceId, String outcome, Map<String, JsonNode> patch,
                           JsonNode output, String actor) {
        NodeInstance ni = nodeInstanceMapper.selectForUpdate(nodeInstanceId);
        if (ni == null || !"WAITING".equals(ni.getStatus())) return;

        Instance instance = instanceMapper.selectForUpdate(ni.getInstanceId());
        if (instance == null || isTerminal(instance.getStatus())) return;

        FlowDefinition flow = support.snapshot(instance.getVersionId());
        NodeDef node = flow.node(ni.getNodeId());
        if (node == null) return;

        Token token = tokenMapper.selectForUpdate(ni.getTokenId());

        Map<String, JsonNode> effectivePatch = patch;
        if (effectivePatch == null && ("ai_agent".equals(node.type()) || "service".equals(node.type()))
                && "ok".equals(outcome)) {
            effectivePatch = outputPatch(node, output, support.env(instance, support.loadVariables(instance.getId())));
        }
        if (effectivePatch != null && !effectivePatch.isEmpty()) {
            support.applyPatch(instance.getId(), effectivePatch, node.id(), actor);
        }

        support.completeNode(ni, outcome, output);
        consume(token);
        support.audit(instance.getId(), "node.resumed", actor,
                Json.obj().put("nodeId", node.id()).put("outcome", outcome));

        finishOrAdvance(instance, flow, node, outcome, token == null ? null : token.getScopeId(),
                token == null ? null : token.getId());
    }

    public Map<String, JsonNode> outputPatch(NodeDef node, JsonNode output, Map<String, Object> env) {
        Map<String, JsonNode> patch = new LinkedHashMap<>();
        JsonNode mapping = node.config() == null ? null : node.config().get("outputMapping");
        if (mapping == null || !mapping.isObject() || output == null) return patch;

        Map<String, Object> local = new LinkedHashMap<>(env);
        local.put("output", Json.convert(output));
        local.put("meta", Json.convert(output.get("_meta")));
        mapping.fields().forEachRemaining(e ->
                patch.put(e.getKey(), Json.valueToTree(support.expressions().eval(e.getValue().asText(), local))));
        return patch;
    }

    // ------------------------------------------------------------------ 完成 / 终止

    public void maybeComplete(Instance instance, NodeDef endNode) {
        if (tokenMapper.countOpen(instance.getId()) > 0) return;
        String outcome = Json.text(endNode.config(), "endOutcome", "done");
        instance.setStatus("COMPLETED");
        instance.setOutcome(outcome);
        instance.setEndedAt(OffsetDateTime.now());
        instanceMapper.updateById(instance);
        support.audit(instance.getId(), "instance.completed", "system", Json.obj().put("outcome", outcome));
        support.emit(instance.getId(), "instance.completed", Json.obj().put("outcome", outcome));
    }

    /** 退回发起人：取消在途令牌与任务，轮次 +1，从 start 重新开始 */
    @Transactional
    public void returnToStart(String instanceId, String actor, String reason) {
        Instance instance = instanceMapper.selectForUpdate(instanceId);
        if (instance == null || isTerminal(instance.getStatus())) return;
        support.audit(instanceId, "instance.returned", actor,
                Json.obj().put("reason", reason == null ? "退回发起人" : reason));
        restartFromStart(instance);
    }

    @Transactional
    public void terminate(Instance instance, String outcome, String actor, String reason) {
        tokenMapper.consumeAll(instance.getId());
        instance.setStatus("TERMINATED");
        instance.setOutcome(outcome);
        instance.setEndedAt(OffsetDateTime.now());
        instanceMapper.updateById(instance);
        support.audit(instance.getId(), "instance.terminated", actor,
                Json.obj().put("reason", reason).put("outcome", outcome));
        support.emit(instance.getId(), "instance.terminated",
                Json.obj().put("reason", reason).put("outcome", outcome));
    }

    private void consume(Token token) {
        if (token == null) return;
        token.setStatus("CONSUMED");
        token.setConsumedAt(OffsetDateTime.now());
        tokenMapper.updateById(token);
    }

    public static boolean isTerminal(String status) {
        return "COMPLETED".equals(status) || "TERMINATED".equals(status);
    }

    public Map<String, NodeExecutor> executors() {
        return executors;
    }

    public EngineSupport support() {
        return support;
    }

    public ObjectNode describeWait(NodeInstance ni) {
        ObjectNode node = Json.obj();
        node.put("nodeId", ni.getNodeId());
        node.put("waitKind", ni.getWaitKind());
        return node;
    }

    // ------------------------------------------------------------------ AI 活动返回

    /** 活动通道返回后：结局判定 → 推进 / 建复核任务（10.3 / 10.5） */
    @Transactional
    public void completeAi(Long nodeInstanceId, JsonNode output, String errorCode) {
        NodeInstance ni = nodeInstanceMapper.selectForUpdate(nodeInstanceId);
        if (ni == null || !"WAITING".equals(ni.getStatus()) || !"ACTIVITY".equals(ni.getWaitKind())) return;

        Instance instance = instanceMapper.selectForUpdate(ni.getInstanceId());
        if (instance == null || isTerminal(instance.getStatus())) return;

        FlowDefinition flow = support.snapshot(instance.getVersionId());
        NodeDef node = flow.node(ni.getNodeId());
        if (node == null) return;

        double confidence = output != null && output.hasNonNull("confidence")
                ? output.get("confidence").asDouble(1.0) : 1.0;
        double threshold = Json.has(node.config(), "confidenceThreshold")
                ? node.config().get("confidenceThreshold").asDouble(0.7) : 0.7;
        boolean forced = false;
        String forceExpr = Json.text(node.config(), "forceHumanWhen", null);
        if (errorCode == null && forceExpr != null && !forceExpr.isBlank()) {
            Map<String, Object> env = support.env(instance, support.loadVariables(instance.getId()));
            env.put("output", Json.convert(output));
            forced = support.expressions().evalBoolean(forceExpr, env);
        }
        com.pipewise.ai.OutcomePolicy.Decision decision =
                com.pipewise.ai.OutcomePolicy.decide(errorCode != null, confidence, threshold, forced);
        String outcome = decision.outcome();
        String reason = decision.reasonCode();

        ni.setReasonCode(reason);
        ni.setOutputJson(output);
        nodeInstanceMapper.updateById(ni);

        if ("ok".equals(outcome)) {
            resumeNode(nodeInstanceId, "ok", null, output, "ai");
            return;
        }
        boolean hasEdge = flow.edgesOn(node.id(), outcome).stream().anyMatch(e -> !e.defaultEdge());
        if (hasEdge) {
            resumeNode(nodeInstanceId, outcome, null, output, "ai");
            return;
        }
        createReviewTask(instance, ni, node, output, reason);
    }

    /** 服务节点调用返回 */
    @Transactional
    public void completeService(Long nodeInstanceId, JsonNode output, String errorCode) {
        NodeInstance ni = nodeInstanceMapper.selectForUpdate(nodeInstanceId);
        if (ni == null || !"WAITING".equals(ni.getStatus()) || !"ACTIVITY".equals(ni.getWaitKind())) return;

        Instance instance = instanceMapper.selectForUpdate(ni.getInstanceId());
        if (instance == null || isTerminal(instance.getStatus())) return;
        FlowDefinition flow = support.snapshot(instance.getVersionId());
        NodeDef node = flow.node(ni.getNodeId());
        if (node == null) return;

        if (errorCode == null) {
            ni.setOutputJson(output);
            nodeInstanceMapper.updateById(ni);
            resumeNode(nodeInstanceId, "ok", null, output, "service");
            return;
        }
        boolean hasEdge = flow.edgesOn(node.id(), "failed").stream().anyMatch(e -> !e.defaultEdge());
        if (hasEdge) {
            resumeNode(nodeInstanceId, "failed", null, output, "service");
            return;
        }
        support.incident(instance.getId(), ni.getId(), null, "SERVICE_FAILED",
                Json.obj().put("nodeId", node.id()).put("error", errorCode));
    }

    private void createReviewTask(Instance instance, NodeInstance ni, NodeDef node, JsonNode output, String reason) {
        List<String> assignees = new java.util.ArrayList<>();
        JsonNode reviewCfg = node.config() == null ? null : node.config().get("humanReview");
        JsonNode configured = reviewCfg == null ? null : reviewCfg.get("assignees");
        if (configured != null) {
            if (configured.isArray()) configured.forEach(n -> assignees.add(n.asText()));
            else for (String part : configured.asText().split(",")) if (!part.isBlank()) assignees.add(part.trim());
        }
        if (assignees.isEmpty()) assignees.add(instance.getInitiator());

        ObjectNode out = Json.obj();
        out.put("reason", reason);
        out.set("aiOutput", output == null ? Json.obj() : output);
        for (String assignee : assignees) {
            Task task = new Task();
            task.setInstanceId(instance.getId());
            task.setNodeInstanceId(ni.getId());
            task.setNodeId(node.id());
            task.setTaskKind("AI_REVIEW");
            task.setAssignee(assignee);
            task.setTitle(instance.getTitle() + " · AI 复核（" + node.displayName() + "）");
            task.setStatus("CREATED");
            task.setAiOutput(output);
            task.setVersion(0);
            task.setCreatedAt(OffsetDateTime.now());
            taskMapper.insert(task);
        }

        ni.setStatus("WAITING");
        ni.setWaitKind("REVIEW");
        nodeInstanceMapper.updateById(ni);

        support.audit(instance.getId(), "ai.need_human", "system",
                Json.obj().put("nodeId", node.id()).put("reason", reason));
        support.emit(instance.getId(), "ai.need_human",
                Json.obj().put("nodeId", node.id()).put("reason", reason));
    }

    public List<Map<String, Object>> openTasks(Long nodeInstanceId) {
        return List.of();
    }
}
