package com.pipewise.ai;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OutcomePolicyTest {

    @Test
    void errorMeansFailed() {
        var decision = OutcomePolicy.decide(true, 0.99, 0.7, false);
        assertThat(decision.outcome()).isEqualTo("failed");
    }

    @Test
    void lowConfidenceGoesToHuman() {
        var decision = OutcomePolicy.decide(false, 0.4, 0.7, false);
        assertThat(decision.outcome()).isEqualTo("need_human");
        assertThat(decision.reasonCode()).isEqualTo("LOW_CONFIDENCE");
    }

    @Test
    void forcedReviewWinsOverConfidence() {
        var decision = OutcomePolicy.decide(false, 0.99, 0.7, true);
        assertThat(decision.outcome()).isEqualTo("need_human");
        assertThat(decision.reasonCode()).isEqualTo("FORCED_REVIEW");
    }

    @Test
    void confidentOutputPasses() {
        var decision = OutcomePolicy.decide(false, 0.85, 0.7, false);
        assertThat(decision.outcome()).isEqualTo("ok");
        assertThat(decision.reasonCode()).isNull();
    }
}
