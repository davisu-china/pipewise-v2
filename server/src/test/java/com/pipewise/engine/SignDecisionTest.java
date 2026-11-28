package com.pipewise.engine;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SignDecisionTest {

    @Test
    void anyApproveFinishesImmediately() {
        assertThat(SignDecision.decide("ANY", 3, 1, 0)).isEqualTo(SignDecision.Status.APPROVED);
    }

    @Test
    void anyNeedsAllRejectionsToReject() {
        assertThat(SignDecision.decide("ANY", 3, 0, 2)).isEqualTo(SignDecision.Status.PENDING);
        assertThat(SignDecision.decide("ANY", 3, 0, 3)).isEqualTo(SignDecision.Status.REJECTED);
    }

    @Test
    void allIsVetoOnFirstReject() {
        assertThat(SignDecision.decide("ALL", 3, 2, 1)).isEqualTo(SignDecision.Status.REJECTED);
        assertThat(SignDecision.decide("ALL", 3, 2, 0)).isEqualTo(SignDecision.Status.PENDING);
        assertThat(SignDecision.decide("ALL", 3, 3, 0)).isEqualTo(SignDecision.Status.APPROVED);
    }

    @Test
    void raceTakesFirstVerdict() {
        assertThat(SignDecision.decide("RACE", 5, 1, 0)).isEqualTo(SignDecision.Status.APPROVED);
        assertThat(SignDecision.decide("RACE", 5, 0, 1)).isEqualTo(SignDecision.Status.REJECTED);
        assertThat(SignDecision.decide("RACE", 5, 0, 0)).isEqualTo(SignDecision.Status.PENDING);
    }
}
