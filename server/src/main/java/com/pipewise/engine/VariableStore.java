package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.Variable;
import com.pipewise.engine.entity.VariableLog;
import com.pipewise.engine.mapper.VariableLogMapper;
import com.pipewise.engine.mapper.VariableMapper;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** 流程上下文：变量读写与变更记录（26 章） */
@Service
public class VariableStore {

    private final VariableMapper variableMapper;
    private final VariableLogMapper logMapper;

    public VariableStore(VariableMapper variableMapper, VariableLogMapper logMapper) {
        this.variableMapper = variableMapper;
        this.logMapper = logMapper;
    }

    public Map<String, JsonNode> load(String instanceId) {
        Map<String, JsonNode> map = new LinkedHashMap<>();
        for (Variable v : variableMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Variable>()
                        .eq("instance_id", instanceId))) {
            map.put(v.getName(), v.getValueJson());
        }
        return map;
    }

    public void apply(String instanceId, Map<String, JsonNode> patch, String sourceNode, String actor) {
        if (patch == null) return;
        Map<String, JsonNode> current = load(instanceId);
        for (Map.Entry<String, JsonNode> e : patch.entrySet()) {
            String name = e.getKey();
            JsonNode value = e.getValue();
            JsonNode old = current.get(name);
            if (Objects.equals(old, value)) continue;
            variableMapper.upsert(instanceId, name, value);

            VariableLog log = new VariableLog();
            log.setInstanceId(instanceId);
            log.setName(name);
            log.setOldValue(old);
            log.setNewValue(value);
            log.setSourceNode(sourceNode);
            log.setActor(actor);
            logMapper.insert(log);
        }
    }
}
