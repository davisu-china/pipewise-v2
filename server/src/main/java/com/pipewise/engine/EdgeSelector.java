package com.pipewise.engine;

import com.pipewise.model.FlowDefinition.EdgeDef;
import com.pipewise.model.FlowDefinition.NodeDef;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** 出边选择：纯函数，便于单测（见 6.2 / 23.5） */
public final class EdgeSelector {

    public record Decision(List<EdgeDef> edges, String error) {
        public boolean failed() { return error != null; }
        static Decision ok(List<EdgeDef> edges) { return new Decision(edges, null); }
        static Decision error(String error) { return new Decision(List.of(), error); }
    }

    private EdgeSelector() {}

    public static Decision select(com.pipewise.model.FlowDefinition flow,
                                  NodeDef node,
                                  String outcome,
                                  Function<String, Boolean> condition) {
        List<EdgeDef> out = flow.outgoing(node.id());
        if (out.isEmpty()) {
            return Decision.error("NO_OUTGOING_EDGE");
        }

        if ("exclusive_gateway".equals(node.type())) {
            List<EdgeDef> defaults = out.stream().filter(EdgeDef::defaultEdge).toList();
            for (EdgeDef edge : out) {
                if (edge.defaultEdge()) continue;
                boolean matched;
                try {
                    matched = Boolean.TRUE.equals(condition.apply(edge.condition()));
                } catch (RuntimeException e) {
                    return Decision.error("EXPRESSION_ERROR:" + e.getMessage());
                }
                if (matched) return Decision.ok(List.of(edge));
            }
            if (defaults.size() == 1) return Decision.ok(List.of(defaults.get(0)));
            return Decision.error("NO_MATCHING_EDGE");
        }

        if ("parallel_gateway".equals(node.type())) {
            return Decision.ok(out);
        }

        List<EdgeDef> matched = out.stream().filter(e -> e.outcome().equals(outcome)).toList();
        if (matched.isEmpty()) {
            return Decision.error("NO_EDGE_FOR_OUTCOME:" + outcome);
        }
        return Decision.ok(new ArrayList<>(matched));
    }
}
