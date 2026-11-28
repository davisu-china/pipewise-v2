package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.*;
import com.pipewise.engine.mapper.*;
import com.pipewise.model.FlowDefinition;
import com.pipewise.model.FlowDefinition.NodeDef;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/** 引擎内部公共能力：快照、上下文、节点实例、作业、审计、事故 */
@Component
public class EngineSupport {

    public static final String LANE_ENGINE = "ENGINE";
    public static final String LANE_ACTIVITY = "ACTIVITY";
    public static final String LANE_BACKGROUND = "BACKGROUND";

    private final DefinitionVersionMapper versionMapper;
    private final NodeInstanceMapper nodeInstanceMapper;
    private final JobMapper jobMapper;
    private final AuditLogMapper auditMapper;
    private final IncidentMapper incidentMapper;
    private final InstanceMapper instanceMapper;
    private final ExpressionEngine expressions;
    private final VariableStore variables;
    private final EventOutboxMapper outboxMapper;

    public EngineSupport(DefinitionVersionMapper versionMapper,
                         NodeInstanceMapper nodeInstanceMapper,
                         JobMapper jobMapper,
                         AuditLogMapper auditMapper,
                         IncidentMapper incidentMapper,
                         InstanceMapper instanceMapper,
                         ExpressionEngine expressions,
                         VariableStore variables,
                         EventOutboxMapper outboxMapper) {
        this.versionMapper = versionMapper;
        this.nodeInstanceMapper = nodeInstanceMapper;
        this.jobMapper = jobMapper;
        this.auditMapper = auditMapper;
        this.incidentMapper = incidentMapper;
        this.instanceMapper = instanceMapper;
        this.expressions = expressions;
        this.variables = variables;
        this.outboxMapper = outboxMapper;
    }

    /** 领域事件写入发件箱：与状态变更同一事务（32.1） */
    public void emit(String instanceId, String eventType, JsonNode payload) {
        EventOutbox event = new EventOutbox();
        event.setEventId(java.util.UUID.randomUUID().toString());
        event.setInstanceId(instanceId);
        event.setEventType(eventType);
        event.setPayload(payload == null ? Json.EMPTY_OBJECT : payload);
        event.setStatus("PENDING");
        event.setAttempts(0);
        event.setNextRetryAt(OffsetDateTime.now());
        event.setCreatedAt(OffsetDateTime.now());
        outboxMapper.insert(event);
    }

    public FlowDefinition snapshot(Long versionId) {
        DefinitionVersion version = versionMapper.selectById(versionId);
        if (version == null) throw new IllegalStateException("流程版本不存在: " + versionId);
        return Json.treeToValue(version.getSnapshot(), FlowDefinition.class);
    }

    public Map<String, JsonNode> loadVariables(String instanceId) {
        return variables.load(instanceId);
    }

    public void applyPatch(String instanceId, Map<String, JsonNode> patch, String sourceNode, String actor) {
        variables.apply(instanceId, patch, sourceNode, actor);
    }

    public ExpressionEngine expressions() {
        return expressions;
    }

    /** 表达式上下文：ctx / nodes / instance */
    public Map<String, Object> env(Instance instance, Map<String, JsonNode> vars) {
        Map<String, Object> env = new LinkedHashMap<>();
        Map<String, Object> ctx = Json.toMap(Json.valueToTree(vars));
        env.put("ctx", ctx);
        Map<String, Object> instanceMap = new LinkedHashMap<>();
        instanceMap.put("id", instance.getId());
        instanceMap.put("businessKey", instance.getBusinessKey());
        instanceMap.put("initiator", instance.getInitiator());
        instanceMap.put("round", instance.getRound());
        env.put("instance", instanceMap);
        env.put("nodes", nodeOutputs(instance.getId()));
        return env;
    }

    private Map<String, Object> nodeOutputs(String instanceId) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (NodeInstance ni : nodeInstanceMapper.listCompleted(instanceId)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("outcome", ni.getOutcome());
            item.put("output", Json.convert(ni.getOutputJson()));
            result.put(ni.getNodeId(), item);
        }
        return result;
    }

    public JsonNode evalToNode(String expression, Map<String, Object> env) {
        return Json.valueToTree(expressions.eval(expression, env));
    }

    public NodeInstance newNodeInstance(Instance instance, Token token, NodeDef node) {
        NodeInstance ni = new NodeInstance();
        ni.setInstanceId(instance.getId());
        ni.setNodeId(node.id());
        ni.setNodeType(node.type());
        ni.setTokenId(token.getId());
        ni.setSeq(nodeInstanceMapper.maxSeq(instance.getId(), node.id()) + 1);
        ni.setStatus("ACTIVE");
        ni.setStartedAt(OffsetDateTime.now());
        nodeInstanceMapper.insert(ni);
        return ni;
    }

    public void markWaiting(NodeInstance ni, String kind) {
        ni.setStatus("WAITING");
        ni.setWaitKind(kind);
        nodeInstanceMapper.updateById(ni);
    }

    public void completeNode(NodeInstance ni, String outcome, JsonNode output) {
        ni.setStatus("COMPLETED");
        ni.setOutcome(outcome);
        ni.setOutputJson(output);
        ni.setEndedAt(OffsetDateTime.now());
        nodeInstanceMapper.updateById(ni);
    }

    public Long enqueue(String lane, String jobType, String instanceId, Long refId, JsonNode payload) {
        return enqueueAt(lane, jobType, instanceId, refId, payload, OffsetDateTime.now());
    }

    public Long enqueueAt(String lane, String jobType, String instanceId, Long refId, JsonNode payload,
                          OffsetDateTime availableAt) {
        Job job = new Job();
        job.setLane(lane);
        job.setJobType(jobType);
        job.setInstanceId(instanceId);
        job.setRefId(refId);
        job.setPayload(payload == null ? Json.EMPTY_OBJECT : payload);
        job.setStatus("PENDING");
        job.setPriority(100);
        job.setAvailableAt(availableAt);
        job.setAttempts(0);
        job.setMaxAttempts(LANE_ACTIVITY.equals(lane) ? 2 : 8);
        job.setCreatedAt(OffsetDateTime.now());
        job.setUpdatedAt(OffsetDateTime.now());
        jobMapper.insert(job);
        return job.getId();
    }

    public void audit(String instanceId, String action, String actor, JsonNode detail) {
        AuditLog log = new AuditLog();
        log.setInstanceId(instanceId);
        log.setAction(action);
        log.setActor(actor);
        log.setDetail(detail);
        auditMapper.insert(log);
    }

    public void incident(String instanceId, Long nodeInstanceId, Long jobId, String type, JsonNode detail) {
        Incident incident = new Incident();
        incident.setInstanceId(instanceId);
        incident.setNodeInstanceId(nodeInstanceId);
        incident.setJobId(jobId);
        incident.setType(type);
        incident.setDetail(detail == null ? Json.EMPTY_OBJECT : detail);
        incident.setStatus("OPEN");
        incidentMapper.insert(incident);

        Instance instance = instanceMapper.selectById(instanceId);
        if (instance != null) {
            instance.setIncidentCount((instance.getIncidentCount() == null ? 0 : instance.getIncidentCount()) + 1);
            instanceMapper.updateById(instance);
        }
    }

    public ObjectNode detail(String key, String value) {
        ObjectNode node = Json.obj();
        node.put(key, value);
        return node;
    }
}
