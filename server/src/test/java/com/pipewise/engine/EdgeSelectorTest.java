package com.pipewise.engine;

import com.pipewise.model.FlowDefinition;
import com.pipewise.model.FlowDefinition.EdgeDef;
import com.pipewise.model.FlowDefinition.NodeDef;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EdgeSelectorTest {

    private final FlowDefinition flow = new FlowDefinition("2", "t", "test", null, List.of(),
            List.of(
                    new NodeDef("ai", "ai_agent", "AI", null),
                    new NodeDef("gw", "exclusive_gateway", "网关", null),
                    new NodeDef("fork", "parallel_gateway", "并行", null),
                    new NodeDef("end", "end", "结束", null)
            ),
            List.of(
                    new EdgeDef("e1", "ai", "end", "ok", null, false, 1),
                    new EdgeDef("e2", "ai", "end", "need_human", null, false, 2),
                    new EdgeDef("g1", "gw", "end", "ok", "ctx.amount > 100", false, 1),
                    new EdgeDef("g2", "gw", "end", "ok", null, true, 2),
                    new EdgeDef("f1", "fork", "end", "ok", null, false, 1),
                    new EdgeDef("f2", "fork", "end", "ok", null, false, 2)
            ));

    @Test
    void selectsEdgeByOutcome() {
        var decision = EdgeSelector.select(flow, flow.node("ai"), "need_human", c -> true);
        assertThat(decision.failed()).isFalse();
        assertThat(decision.edges()).extracting(EdgeDef::id).containsExactly("e2");
    }

    @Test
    void missingOutcomeIsReported() {
        var decision = EdgeSelector.select(flow, flow.node("ai"), "failed", c -> true);
        assertThat(decision.failed()).isTrue();
        assertThat(decision.error()).contains("NO_EDGE_FOR_OUTCOME");
    }

    @Test
    void exclusiveTakesFirstTrueCondition() {
        var decision = EdgeSelector.select(flow, flow.node("gw"), "ok", c -> c.contains("amount"));
        assertThat(decision.edges()).extracting(EdgeDef::id).containsExactly("g1");
    }

    @Test
    void exclusiveFallsBackToDefaultEdge() {
        var decision = EdgeSelector.select(flow, flow.node("gw"), "ok", c -> false);
        assertThat(decision.edges()).extracting(EdgeDef::id).containsExactly("g2");
    }

    @Test
    void parallelTakesAllEdges() {
        var decision = EdgeSelector.select(flow, flow.node("fork"), "ok", c -> true);
        assertThat(decision.edges()).extracting(EdgeDef::id).containsExactly("f1", "f2");
    }

    @Test
    void conditionErrorIsReported() {
        var decision = EdgeSelector.select(flow, flow.node("gw"), "ok", c -> {
            throw new IllegalArgumentException("boom");
        });
        assertThat(decision.failed()).isTrue();
        assertThat(decision.error()).contains("EXPRESSION_ERROR");
    }
}
