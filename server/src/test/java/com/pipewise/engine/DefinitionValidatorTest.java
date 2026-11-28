package com.pipewise.engine;

import com.pipewise.common.Json;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DefinitionValidatorTest {

    private final DefinitionValidator validator = new DefinitionValidator(new ExpressionEngine());

    private String flow(String nodes, String edges) {
        return """
                {"schemaVersion":"2","key":"t","name":"test",
                 "settings":{"maxSteps":100},
                 "variables":[],
                 "nodes":[%s],
                 "edges":[%s]}
                """.formatted(nodes, edges);
    }

    @Test
    void acceptsMinimalValidFlow() {
        var errors = validator.validate(Json.parse(flow(
                """
                {"id":"start","type":"start"},
                {"id":"a","type":"approval","config":{"assignees":["initiator"]}},
                {"id":"end","type":"end"}
                """,
                """
                {"id":"e1","from":"start","to":"a"},
                {"id":"e2","from":"a","to":"end","on":"approve"}
                """)));
        assertThat(errors).isEmpty();
    }

    @Test
    void requiresExactlyOneStart() {
        var errors = validator.validate(Json.parse(flow(
                """
                {"id":"a","type":"approval"},
                {"id":"end","type":"end"}
                """,
                """
                {"id":"e1","from":"a","to":"end","on":"approve"}
                """)));
        assertThat(errors).anyMatch(e -> e.contains("start"));
    }

    @Test
    void detectsUnreachableNode() {
        var errors = validator.validate(Json.parse(flow(
                """
                {"id":"start","type":"start"},
                {"id":"a","type":"approval"},
                {"id":"orphan","type":"approval"},
                {"id":"end","type":"end"}
                """,
                """
                {"id":"e1","from":"start","to":"a"},
                {"id":"e2","from":"a","to":"end","on":"approve"}
                """)));
        assertThat(errors).anyMatch(e -> e.contains("不可达") && e.contains("orphan"));
    }

    @Test
    void gatewayEdgeNeedsCondition() {
        var errors = validator.validate(Json.parse(flow(
                """
                {"id":"start","type":"start"},
                {"id":"gw","type":"exclusive_gateway"},
                {"id":"end","type":"end"}
                """,
                """
                {"id":"e1","from":"start","to":"gw"},
                {"id":"e2","from":"gw","to":"end","on":"ok"}
                """)));
        assertThat(errors).anyMatch(e -> e.contains("必须有条件"));
    }

    @Test
    void approvalNeedsApproveEdge() {
        var errors = validator.validate(Json.parse(flow(
                """
                {"id":"start","type":"start"},
                {"id":"a","type":"approval"},
                {"id":"end","type":"end"}
                """,
                """
                {"id":"e1","from":"start","to":"a"},
                {"id":"e2","from":"a","to":"end","on":"reject"}
                """)));
        assertThat(errors).anyMatch(e -> e.contains("approve"));
    }

    @Test
    void rejectsBrokenExpression() {
        var errors = validator.validate(Json.parse(flow(
                """
                {"id":"start","type":"start"},
                {"id":"gw","type":"exclusive_gateway"},
                {"id":"end","type":"end"}
                """,
                """
                {"id":"e1","from":"start","to":"gw"},
                {"id":"e2","from":"gw","to":"end","condition":"ctx.amount >","order":1},
                {"id":"e3","from":"gw","to":"end","isDefault":true}
                """)));
        assertThat(errors).anyMatch(e -> e.contains("V-06"));
    }
}
