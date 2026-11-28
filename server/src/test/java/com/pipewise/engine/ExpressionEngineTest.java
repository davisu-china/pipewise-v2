package com.pipewise.engine;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExpressionEngineTest {

    private final ExpressionEngine engine = new ExpressionEngine();

    @Test
    void evaluatesConditionsAgainstContext() {
        Map<String, Object> env = Map.of("ctx", Map.of("amount", 600000, "risk", Map.of("riskLevel", "high")));
        assertThat(engine.evalBoolean("ctx.amount > 500000", env)).isTrue();
        assertThat(engine.evalBoolean("ctx.risk.riskLevel == 'high'", env)).isTrue();
        assertThat(engine.evalBoolean("ctx.amount < 100", env)).isFalse();
    }

    @Test
    void supportsTernaryAndFunctions() {
        Map<String, Object> env = Map.of("ctx", Map.of("days", 5));
        assertThat(engine.eval("ctx.days > 3 ? 'long' : 'short'", env)).isEqualTo("long");
    }

    @Test
    void rejectsStatementsAndLoops() {
        assertThatThrownBy(() -> engine.validate("for (i in [1,2]) { i }"))
                .hasMessageContaining("不支持的语法");
        assertThatThrownBy(() -> engine.validate("let a = 1"))
                .hasMessageContaining("不支持的语法");
    }

    @Test
    void rejectsBrokenExpressions() {
        assertThatThrownBy(() -> engine.validate("ctx.amount >"))
                .hasMessageContaining("无法解析");
    }

    @Test
    void nullPathAccessYieldsNull() {
        Map<String, Object> env = Map.of("ctx", Map.of("a", Map.of()));
        assertThat(engine.eval("ctx.a.b", env)).isNull();
    }
}
