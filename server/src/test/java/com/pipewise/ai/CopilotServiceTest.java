package com.pipewise.ai;

import com.pipewise.engine.DefinitionValidator;
import com.pipewise.engine.ExpressionEngine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CopilotServiceTest {

    private final CopilotService copilot = new CopilotService(
            new MockModelProvider(), new AgentRuntime(new MockModelProvider()),
            new DefinitionValidator(new ExpressionEngine()));

    @Test
    void generatesValidDraftFromDescription() {
        var result = copilot.generate("员工请假，三天以内主管审批，超过三天加部门负责人");
        assertThat(result.errors()).isEmpty();
        assertThat(result.schema().get("nodes").size()).isGreaterThanOrEqualTo(3);
        assertThat(result.schema().get("key").asText()).startsWith("copilot_");
    }

    @Test
    void addsAiNodeWhenDescriptionMentionsAssessment() {
        var result = copilot.generate("合同 AI 风险评估后由法务审批");
        var types = result.schema().get("nodes").findValuesAsText("type");
        assertThat(types).contains("ai_agent", "approval", "start", "end");
        assertThat(result.errors()).isEmpty();
    }
}
