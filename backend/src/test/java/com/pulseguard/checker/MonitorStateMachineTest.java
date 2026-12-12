package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.MonitorStateMachine.HealthState;
import com.pulseguard.checker.MonitorStateMachine.MonitorSnapshot;
import com.pulseguard.checker.MonitorStateMachine.TransitionResult;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MonitorStateMachineTest {

    private final MonitorStateMachine stateMachine = new MonitorStateMachine();

    @Test
    void pendingTransitionsToUpOnHealthyProbe() {
        TransitionResult result = stateMachine.evaluate(
                new MonitorSnapshot(HealthState.PENDING, 0, false),
                CheckOutcome.SUCCESS);

        assertThat(result.previousState()).isEqualTo(HealthState.PENDING);
        assertThat(result.nextState()).isEqualTo(HealthState.UP);
        assertThat(result.consecutiveFailures()).isZero();
        assertThat(result.stateChanged()).isTrue();
        assertThat(result.openIncident()).isFalse();
        assertThat(result.resolveIncident()).isFalse();
        assertThat(result.emitAlert()).isFalse();
    }

    @Test
    void steadyUpRemainsUpWithZeroStateChange() {
        TransitionResult result = stateMachine.evaluate(
                new MonitorSnapshot(HealthState.UP, 0, false),
                CheckOutcome.SUCCESS);

        assertThat(result.nextState()).isEqualTo(HealthState.UP);
        assertThat(result.consecutiveFailures()).isZero();
        assertThat(result.stateChanged()).isFalse();
        assertThat(result.openIncident()).isFalse();
        assertThat(result.emitAlert()).isFalse();
    }

    @Test
    void singleFailureOrDegradedLatencyMovesUpAndRecoveredToDegradedWithoutIncident() {
        for (HealthState start : new HealthState[]{HealthState.UP, HealthState.RECOVERED}) {
            for (CheckOutcome failure : new CheckOutcome[]{CheckOutcome.HTTP_ERROR, CheckOutcome.DEGRADED_LATENCY}) {
                TransitionResult result = stateMachine.evaluate(
                        new MonitorSnapshot(start, 0, false),
                        failure);

                assertThat(result.nextState()).isEqualTo(HealthState.DEGRADED);
                assertThat(result.consecutiveFailures()).isEqualTo(1);
                assertThat(result.stateChanged()).isTrue();
                assertThat(result.openIncident()).isFalse();
                assertThat(result.emitAlert()).isFalse();
                assertThat(result.scheduleConfirmationRetry()).isTrue();
            }
        }
    }

    @Test
    void degradedSelfHealsToUpOnHealthyProbeWithZeroFalseAlarm() {
        TransitionResult result = stateMachine.evaluate(
                new MonitorSnapshot(HealthState.DEGRADED, 2, false),
                CheckOutcome.SUCCESS);

        assertThat(result.nextState()).isEqualTo(HealthState.UP);
        assertThat(result.consecutiveFailures()).isZero();
        assertThat(result.stateChanged()).isTrue();
        assertThat(result.openIncident()).isFalse();
        assertThat(result.resolveIncident()).isFalse();
        assertThat(result.emitAlert()).isFalse();
    }

    @Test
    void threeConsecutiveFailuresTransitionToConfirmedDownAndOpenIncidentOnce() {
        MonitorSnapshot s0 = new MonitorSnapshot(HealthState.UP, 0, false);

        TransitionResult t1 = stateMachine.evaluate(s0, CheckOutcome.TIMEOUT);
        assertThat(t1.nextState()).isEqualTo(HealthState.DEGRADED);
        assertThat(t1.consecutiveFailures()).isEqualTo(1);
        assertThat(t1.openIncident()).isFalse();

        TransitionResult t2 = stateMachine.evaluate(
                new MonitorSnapshot(t1.nextState(), t1.consecutiveFailures(), false),
                CheckOutcome.NETWORK_ERROR);
        assertThat(t2.nextState()).isEqualTo(HealthState.DEGRADED);
        assertThat(t2.consecutiveFailures()).isEqualTo(2);
        assertThat(t2.openIncident()).isFalse();
        assertThat(t2.emitAlert()).isFalse();

        TransitionResult t3 = stateMachine.evaluate(
                new MonitorSnapshot(t2.nextState(), t2.consecutiveFailures(), false),
                CheckOutcome.HTTP_ERROR);
        assertThat(t3.nextState()).isEqualTo(HealthState.CONFIRMED_DOWN);
        assertThat(t3.consecutiveFailures()).isEqualTo(3);
        assertThat(t3.stateChanged()).isTrue();
        assertThat(t3.openIncident()).isTrue();
        assertThat(t3.emitAlert()).isTrue();
        assertThat(t3.scheduleConfirmationRetry()).isFalse();

        // 4th consecutive failure stays CONFIRMED_DOWN without re-opening or spamming
        TransitionResult t4 = stateMachine.evaluate(
                new MonitorSnapshot(t3.nextState(), t3.consecutiveFailures(), false),
                CheckOutcome.HTTP_ERROR);
        assertThat(t4.nextState()).isEqualTo(HealthState.CONFIRMED_DOWN);
        assertThat(t4.consecutiveFailures()).isEqualTo(4);
        assertThat(t4.stateChanged()).isFalse();
        assertThat(t4.openIncident()).isFalse();
        assertThat(t4.emitAlert()).isFalse();
    }

    @Test
    void confirmedDownRecoversToRecoveredThenUp() {
        TransitionResult recovery = stateMachine.evaluate(
                new MonitorSnapshot(HealthState.CONFIRMED_DOWN, 4, false),
                CheckOutcome.SUCCESS);

        assertThat(recovery.nextState()).isEqualTo(HealthState.RECOVERED);
        assertThat(recovery.consecutiveFailures()).isZero();
        assertThat(recovery.stateChanged()).isTrue();
        assertThat(recovery.resolveIncident()).isTrue();
        assertThat(recovery.emitAlert()).isTrue();

        TransitionResult steadyUp = stateMachine.evaluate(
                new MonitorSnapshot(recovery.nextState(), recovery.consecutiveFailures(), false),
                CheckOutcome.SUCCESS);

        assertThat(steadyUp.nextState()).isEqualTo(HealthState.UP);
        assertThat(steadyUp.consecutiveFailures()).isZero();
        assertThat(steadyUp.stateChanged()).isTrue();
        assertThat(steadyUp.resolveIncident()).isFalse();
        assertThat(steadyUp.emitAlert()).isFalse();
    }

    @Test
    void pausedRemainsUnchangedUntilUnpaused() {
        TransitionResult pausedHealthy = stateMachine.evaluate(
                new MonitorSnapshot(HealthState.PAUSED, 2, true),
                CheckOutcome.SUCCESS);
        assertThat(pausedHealthy.nextState()).isEqualTo(HealthState.PAUSED);
        assertThat(pausedHealthy.consecutiveFailures()).isEqualTo(2);
        assertThat(pausedHealthy.stateChanged()).isFalse();
        assertThat(pausedHealthy.openIncident()).isFalse();
        assertThat(pausedHealthy.resolveIncident()).isFalse();

        TransitionResult pausedFail = stateMachine.evaluate(
                new MonitorSnapshot(HealthState.PAUSED, 2, true),
                CheckOutcome.HTTP_ERROR);
        assertThat(pausedFail.nextState()).isEqualTo(HealthState.PAUSED);
        assertThat(pausedFail.consecutiveFailures()).isEqualTo(2);
        assertThat(pausedFail.stateChanged()).isFalse();

        TransitionResult unpausedHealthy = stateMachine.evaluate(
                new MonitorSnapshot(HealthState.PAUSED, 2, false),
                CheckOutcome.SUCCESS);
        assertThat(unpausedHealthy.nextState()).isEqualTo(HealthState.UP);
        assertThat(unpausedHealthy.consecutiveFailures()).isZero();
        assertThat(unpausedHealthy.stateChanged()).isTrue();

        TransitionResult unpausedFail = stateMachine.evaluate(
                new MonitorSnapshot(HealthState.PAUSED, 0, false),
                CheckOutcome.BODY_TOO_LARGE);
        assertThat(unpausedFail.nextState()).isEqualTo(HealthState.DEGRADED);
        assertThat(unpausedFail.consecutiveFailures()).isEqualTo(1);
        assertThat(unpausedFail.stateChanged()).isTrue();
    }
}
