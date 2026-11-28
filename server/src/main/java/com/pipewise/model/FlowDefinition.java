package com.pipewise.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Comparator;
import java.util.List;

/**
 * 运行期快照模型，与 wf_definition_version.snapshot 一一对应。
 * schemaVersion = 2：边带结局 on，节点配置结构化。
 */
public record FlowDefinition(
        String schemaVersion,
        String key,
        String name,
        Settings settings,
        List<VariableDef> variables,
        List<NodeDef> nodes,
        List<EdgeDef> edges) {

    public record Settings(Integer maxSteps, Integer maxNodeActivations, JsonNode budget) {}

    public record VariableDef(String name, String type, Boolean required, JsonNode defaultValue) {}

    public record NodeDef(String id, String type, String name, JsonNode config) {
        public String displayName() {
            return name == null || name.isBlank() ? id : name;
        }
    }

    public record EdgeDef(String id, String from, String to, String on,
                          String condition, Boolean isDefault, Integer order) {
        public String outcome() {
            return on == null || on.isBlank() ? "ok" : on;
        }
        public boolean defaultEdge() {
            return Boolean.TRUE.equals(isDefault);
        }
    }

    public NodeDef node(String nodeId) {
        if (nodes == null) return null;
        return nodes.stream().filter(n -> n.id().equals(nodeId)).findFirst().orElse(null);
    }

    public List<EdgeDef> outgoing(String nodeId) {
        if (edges == null) return List.of();
        return edges.stream()
                .filter(e -> nodeId.equals(e.from()))
                .sorted(Comparator.comparingInt(e -> e.order() == null ? 100 : e.order()))
                .toList();
    }

    public List<EdgeDef> edgesOn(String nodeId, String outcome) {
        return outgoing(nodeId).stream().filter(e -> e.outcome().equals(outcome)).toList();
    }

    public int maxSteps() {
        return settings == null || settings.maxSteps() == null ? 500 : settings.maxSteps();
    }

    public int maxNodeActivations() {
        return settings == null || settings.maxNodeActivations() == null ? 20 : settings.maxNodeActivations();
    }

    public VariableDef variable(String name) {
        if (variables == null) return null;
        return variables.stream().filter(v -> v.name().equals(name)).findFirst().orElse(null);
    }
}
