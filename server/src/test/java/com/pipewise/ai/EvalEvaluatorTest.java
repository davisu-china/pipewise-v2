package com.pipewise.ai;

import com.pipewise.common.Json;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EvalEvaluatorTest {

    private final EvalEvaluator evaluator = new EvalEvaluator();

    @Test
    void passesWhenAllFieldsMatch() {
        var score = evaluator.evaluate(
                Json.parse("""
                        {"riskLevel":"high","_contains":"付款风险"}
                        """),
                Json.parse("""
                        {"riskLevel":"High","summary":"合同含付款风险，建议复核"}
                        """));
        assertThat(score.passed()).isTrue();
    }

    @Test
    void failsOnFieldMismatchAndReportsWhich() {
        var score = evaluator.evaluate(
                Json.parse("""
                        {"riskLevel":"high"}
                        """),
                Json.parse("""
                        {"riskLevel":"low"}
                        """));
        assertThat(score.passed()).isFalse();
        assertThat(score.detail().get("failed").asText()).isEqualTo("riskLevel");
    }

    @Test
    void numbersUseTolerance() {
        assertThat(evaluator.evaluate(Json.parse("""
                {"amount": 100.00001}
                """), Json.parse("""
                {"amount": 100}
                """)).passed()).isTrue();
    }

    @Test
    void containsDirectiveIsChecked() {
        assertThat(evaluator.evaluate(Json.parse("""
                {"_contains": "付款周期"}
                """), Json.parse("""
                {"summary": "付款周期过长"}
                """)).passed()).isTrue();
        assertThat(evaluator.evaluate(Json.parse("""
                {"_contains": "不存在"}
                """), Json.parse("""
                {"summary": "付款周期过长"}
                """)).passed()).isFalse();
    }

    @Test
    void nonObjectOutputFails() {
        var score = evaluator.evaluate(Json.parse("{}"), Json.parse("\"plain text\""));
        assertThat(score.passed()).isFalse();
    }
}
