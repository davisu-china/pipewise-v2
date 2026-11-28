package com.pipewise.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.Json;
import com.pipewise.model.FlowDefinition;
import com.pipewise.model.FlowDefinition.EdgeDef;
import com.pipewise.model.FlowDefinition.NodeDef;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 发布校验（6.5）：阻断级规则 V-01 ~ V-11 中的 MVP 子集 */
@Component
public class DefinitionValidator {

    private final ExpressionEngine expressions;

    public DefinitionValidator(ExpressionEngine expressions) {
        this.expressions = expressions;
    }

    public List<String> validate(JsonNode snapshot) {
        List<String> errors = new ArrayList<>();
        FlowDefinition flow;
        try {
            flow = Json.treeToValue(snapshot, FlowDefinition.class);
        } catch (RuntimeException e) {
            return List.of("快照结构无法解析: " + e.getMessage());
        }

        if (flow.nodes() == null || flow.nodes().isEmpty()) {
            return List.of("V-01 流程至少需要一个节点");
        }

        Set<String> ids = new HashSet<>();
        int starts = 0, ends = 0;
        for (NodeDef node : flow.nodes()) {
            if (node.id() == null || node.id().isBlank()) {
                errors.add("V-01 存在没有 id 的节点");
                continue;
            }
            if (!ids.add(node.id())) errors.add("V-01 节点 id 重复: " + node.id());
            if ("start".equals(node.type())) starts++;
            if ("end".equals(node.type())) ends++;
        }
        if (starts != 1) errors.add("V-01 必须且只能有一个 start 节点，当前 " + starts);
        if (ends < 1) errors.add("V-01 至少需要一个 end 节点");

        List<EdgeDef> edges = flow.edges() == null ? List.of() : flow.edges();
        Set<String> edgeIds = new HashSet<>();
        for (EdgeDef edge : edges) {
            if (!edgeIds.add(edge.id())) errors.add("V-01 边 id 重复: " + edge.id());
            if (flow.node(edge.from()) == null) errors.add("V-02 边的起点不存在: " + edge.from());
            if (flow.node(edge.to()) == null) errors.add("V-02 边的终点不存在: " + edge.to());
        }

        for (NodeDef node : flow.nodes()) {
            List<EdgeDef> out = flow.outgoing(node.id());
            boolean hasIn = edges.stream().anyMatch(e -> node.id().equals(e.to()));
            if (!"start".equals(node.type()) && !hasIn) errors.add("V-02 节点缺少入边: " + node.id());
            if (!"end".equals(node.type()) && out.isEmpty()) errors.add("V-02 节点缺少出边: " + node.id());

            if ("exclusive_gateway".equals(node.type())) {
                long defaults = out.stream().filter(EdgeDef::defaultEdge).count();
                if (defaults > 1) errors.add("V-03 排他网关最多一条默认边: " + node.id());
                for (EdgeDef e : out) {
                    if (!e.defaultEdge() && (e.condition() == null || e.condition().isBlank())) {
                        errors.add("V-03 排他网关的非默认边必须有条件: " + e.id());
                    }
                }
            }
            if ("parallel_gateway".equals(node.type())) {
                String direction = Json.text(node.config(), "direction", "fork");
                if ("fork".equals(direction) && Json.text(node.config(), "pairedJoin", null) == null) {
                    errors.add("V-04 并行分叉必须配置 pairedJoin: " + node.id());
                }
            }
            if ("approval".equals(node.type())) {
                if (out.stream().noneMatch(e -> "approve".equals(e.outcome()))) {
                    errors.add("V-05 审批节点缺少 approve 出边: " + node.id());
                }
            }
            if ("ai_agent".equals(node.type())) {
                if (Json.text(node.config(), "agentKey", null) == null) {
                    errors.add("V-07 AI 节点缺少 agentKey: " + node.id());
                }
            }
            for (EdgeDef e : out) {
                if (e.condition() != null && !e.condition().isBlank()) {
                    try {
                        expressions.validate(e.condition());
                    } catch (RuntimeException ex) {
                        errors.add("V-06 条件表达式无法解析（边 " + e.id() + "）: " + ex.getMessage());
                    }
                }
            }
        }

        // 可达性：从 start 出发
        NodeDef start = flow.nodes().stream().filter(n -> "start".equals(n.type())).findFirst().orElse(null);
        if (start != null) {
            Set<String> reached = new HashSet<>();
            List<String> queue = new ArrayList<>(List.of(start.id()));
            while (!queue.isEmpty()) {
                String current = queue.remove(0);
                if (!reached.add(current)) continue;
                for (EdgeDef e : flow.outgoing(current)) {
                    if (e.to() != null) queue.add(e.to());
                }
            }
            for (NodeDef node : flow.nodes()) {
                if (!reached.contains(node.id())) errors.add("V-02 存在从 start 不可达的节点: " + node.id());
            }
        }

        return errors;
    }
}
