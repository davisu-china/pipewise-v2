package com.pipewise;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.ai.AgentService;
import com.pipewise.ai.EvalService;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import com.pipewise.engine.entity.EvalCase;
import com.pipewise.engine.entity.EvalDataset;
import com.pipewise.engine.entity.EvalRun;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class EvalGateTest {

    @Autowired AgentService agents;
    @Autowired EvalService evals;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach
    void reset() {
        jdbc.execute("""
                TRUNCATE wf_definition, wf_definition_version, wf_instance, wf_token, wf_join_scope,
                         wf_node_instance, wf_job, wf_variable, wf_variable_log, wf_sign_session,
                         wf_task, wf_incident, wf_audit_log, wf_form_data, ai_agent, ai_agent_version,
                         ai_agent_run, ai_eval_dataset, ai_eval_case, ai_eval_run, ai_eval_result
                         RESTART IDENTITY CASCADE
                """);
        agents.create("risk", "风险 Agent", "assess", null, Json.parse("""
                {"systemPrompt":"评估风险","userTemplate":"金额 {{amount}}",
                 "modelPolicy":{"primary":"mock-large","temperature":0},
                 "gate":{"enabled":true,"minPassRate":0.9,"minCases":2}}
                """));
    }

    @Test
    void cannotPublishWithoutEvaluation() {
        assertThatThrownBy(() -> agents.publish("risk", "tester", false, null))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("GATE_NOT_EVALUATED"));
    }

    @Test
    void passingEvaluationUnlocksPublishAndChangingDraftResetsIt() {
        EvalDataset dataset = evals.createDataset("risk", "合同样本");
        evals.addCase(dataset.getId(), Json.parse("""
                {"amount": 100}
                """), Json.parse("""
                {"riskLevel": "low"}
                """), "manual");
        evals.addCase(dataset.getId(), Json.parse("""
                {"amount": 600000}
                """), Json.parse("""
                {"riskLevel": "high"}
                """), "manual");

        EvalRun run = evals.run("risk", dataset.getId(), "tester");
        assertThat(run.getGateResult().get("passed").asBoolean()).isTrue();

        var version = agents.publish("risk", "tester", false, null);
        assertThat(version.getGateStatus()).isEqualTo("PASSED");

        // 改草稿 → 内容哈希变化 → 旧评测不再有效
        var agent = agents.get("risk");
        JsonNode spec = agent.getDraftSpec().deepCopy();
        ((com.fasterxml.jackson.databind.node.ObjectNode) spec).put("systemPrompt", "新的提示词");
        agents.saveDraft("risk", spec, agent.getDraftRev());

        assertThatThrownBy(() -> agents.publish("risk", "tester", false, null))
                .satisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("GATE_NOT_EVALUATED"));
    }

    @Test
    void failingEvaluationBlocksPublishUnlessWaived() {
        EvalDataset dataset = evals.createDataset("risk", "不达标样本");
        evals.addCase(dataset.getId(), Json.parse("""
                {"amount": 600000}
                """), Json.parse("""
                {"riskLevel": "low"}
                """), "manual");
        evals.addCase(dataset.getId(), Json.parse("""
                {"amount": 100}
                """), Json.parse("""
                {"riskLevel": "high"}
                """), "manual");

        EvalRun run = evals.run("risk", dataset.getId(), "tester");
        assertThat(run.getGateResult().get("passed").asBoolean()).isFalse();

        assertThatThrownBy(() -> agents.publish("risk", "tester", false, null))
                .satisfies(e -> assertThat(((ApiException) e).code()).isEqualTo("GATE_NOT_PASSED"));

        assertThatThrownBy(() -> agents.publish("risk", "tester", true, " "))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("原因");

        var version = agents.publish("risk", "tester", true, "法务已口头确认");
        assertThat(version.getGateStatus()).isEqualTo("WAIVED");
        assertThat(version.getWaiveReason()).isEqualTo("法务已口头确认");
    }
}
