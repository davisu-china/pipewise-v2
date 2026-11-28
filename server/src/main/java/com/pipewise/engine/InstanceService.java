package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Ids;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.Definition;
import com.pipewise.engine.entity.DefinitionVersion;
import com.pipewise.engine.entity.Instance;
import com.pipewise.engine.entity.NodeInstance;
import com.pipewise.engine.entity.Task;
import com.pipewise.engine.mapper.*;
import com.pipewise.model.FlowDefinition;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class InstanceService {

    private final InstanceMapper instanceMapper;
    private final DefinitionMapper definitionMapper;
    private final DefinitionVersionMapper versionMapper;
    private final NodeInstanceMapper nodeInstanceMapper;
    private final TaskMapper taskMapper;
    private final EngineSupport support;
    private final EngineService engine;

    public InstanceService(InstanceMapper instanceMapper, DefinitionMapper definitionMapper,
                           DefinitionVersionMapper versionMapper, NodeInstanceMapper nodeInstanceMapper,
                           TaskMapper taskMapper, EngineSupport support, EngineService engine) {
        this.instanceMapper = instanceMapper;
        this.definitionMapper = definitionMapper;
        this.versionMapper = versionMapper;
        this.nodeInstanceMapper = nodeInstanceMapper;
        this.taskMapper = taskMapper;
        this.support = support;
        this.engine = engine;
    }

    @Transactional
    public Instance start(String definitionKey, Integer version, String businessKey,
                          String title, String initiator, JsonNode variables) {
        Definition definition = definitionMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Definition>().eq("key", definitionKey));
        if (definition == null) throw ApiException.notFound("流程定义 " + definitionKey);

        int v = version != null ? version : (definition.getDefaultVersion() == null ? 0 : definition.getDefaultVersion());
        if (v <= 0) throw ApiException.invalid("VERSION_NOT_PUBLISHED", "流程尚未发布", null);

        DefinitionVersion dv = versionMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<DefinitionVersion>()
                        .eq("definition_id", definition.getId()).eq("version", v));
        if (dv == null) throw ApiException.notFound("流程版本 " + v);

        String bk = (businessKey == null || businessKey.isBlank())
                ? "bk_" + System.currentTimeMillis() : businessKey;
        Instance existing = instanceMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Instance>()
                        .eq("definition_key", definitionKey).eq("business_key", bk));
        if (existing != null) return existing;

        Instance instance = new Instance();
        instance.setId(Ids.instanceId());
        instance.setDefinitionId(definition.getId());
        instance.setDefinitionKey(definitionKey);
        instance.setVersionId(dv.getId());
        instance.setBusinessKey(bk);
        instance.setTitle(title == null || title.isBlank() ? definition.getName() : title);
        instance.setInitiator(initiator == null || initiator.isBlank() ? "system" : initiator);
        instance.setStatus("RUNNING");
        instance.setRound(1);
        instance.setStepCount(0);
        instance.setIncidentCount(0);
        instance.setAiCost(java.math.BigDecimal.ZERO);
        instance.setCreatedAt(OffsetDateTime.now());
        instanceMapper.insert(instance);

        FlowDefinition flow = support.snapshot(dv.getId());
        engine.start(instance, flow, Json.toMap(variables) == null ? Map.of() : convert(variables));
        support.emit(instance.getId(), "instance.started",
                Json.obj().put("definitionKey", definitionKey).put("businessKey", bk));
        return instance;
    }

    private Map<String, JsonNode> convert(JsonNode variables) {
        Map<String, JsonNode> map = new LinkedHashMap<>();
        if (variables != null && variables.isObject()) {
            variables.fields().forEachRemaining(e -> map.put(e.getKey(), e.getValue()));
        }
        return map;
    }

    public List<Instance> list(String definitionKey, String status, String initiator) {
        var query = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Instance>();
        if (definitionKey != null && !definitionKey.isBlank()) query.eq("definition_key", definitionKey);
        if (status != null && !status.isBlank()) query.eq("status", status);
        if (initiator != null && !initiator.isBlank()) query.eq("initiator", initiator);
        query.orderByDesc("created_at").last("LIMIT 200");
        return instanceMapper.selectList(query);
    }

    public Map<String, Object> detail(String id) {
        Instance instance = instanceMapper.selectById(id);
        if (instance == null) throw ApiException.notFound("实例");
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("instance", instance);
        result.put("variables", support.loadVariables(id));
        result.put("nodes", nodeInstanceMapper.listByInstance(id));
        result.put("tasks", taskMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Task>()
                        .eq("instance_id", id).orderByAsc("id")));
        result.put("waiting", waitingNodes(id));
        return result;
    }

    private List<Map<String, Object>> waitingNodes(String instanceId) {
        return nodeInstanceMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<NodeInstance>()
                        .eq("instance_id", instanceId).eq("status", "WAITING"))
                .stream().map(ni -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("nodeInstanceId", ni.getId());
                    m.put("nodeId", ni.getNodeId());
                    m.put("waitKind", ni.getWaitKind());
                    return m;
                }).toList();
    }

    @Transactional
    public void terminate(String id, String actor, String reason) {
        Instance instance = instanceMapper.selectForUpdate(id);
        if (instance == null) throw ApiException.notFound("实例");
        if (EngineService.isTerminal(instance.getStatus())) return;
        engine.terminate(instance, "terminated", actor, reason == null ? "手动终止" : reason);
    }

    @Transactional
    public void withdraw(String id, String actor) {
        Instance instance = instanceMapper.selectForUpdate(id);
        if (instance == null) throw ApiException.notFound("实例");
        if (!"RUNNING".equals(instance.getStatus())) {
            throw ApiException.conflict("INSTANCE_NOT_RUNNING", "实例不在运行中");
        }
        engine.terminate(instance, "withdrawn", actor, "发起人撤回");
    }
}
