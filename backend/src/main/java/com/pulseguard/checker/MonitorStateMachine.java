package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class MonitorStateMachine {

    public static final int FAILURE_THRESHOLD = 3;
    private static final int MAX_CONSECUTIVE_FAILURES = 100_000;

    public enum HealthState {
        PENDING,
        UP,
        DEGRADED,
        CONFIRMED_DOWN,
        RECOVERED,
        PAUSED
    }

    public record MonitorSnapshot(
            HealthState healthState,
            int consecutiveFailures,
            boolean paused
    ) {
    }

    public record TransitionResult(
            HealthState previousState,
            HealthState nextState,
            int consecutiveFailures,
            boolean stateChanged,
            boolean openIncident,
            boolean resolveIncident,
            boolean emitAlert,
            boolean scheduleConfirmationRetry
    ) {
    }

    public TransitionResult evaluate(MonitorSnapshot snapshot, SafeHttpProber.ProbeOutcome probeOutcome) {
        Objects.requireNonNull(probeOutcome, "probeOutcome is required");
        return evaluate(snapshot, probeOutcome.outcome());
    }

    public TransitionResult evaluate(MonitorSnapshot snapshot, CheckOutcome outcome) {
        Objects.requireNonNull(snapshot, "snapshot is required");
        Objects.requireNonNull(outcome, "outcome is required");

        HealthState previous = snapshot.healthState() == null ? HealthState.PENDING : snapshot.healthState();
        if (snapshot.paused()) {
            return new TransitionResult(
                    previous,
                    HealthState.PAUSED,
                    snapshot.consecutiveFailures(),
                    previous != HealthState.PAUSED,
                    false,
                    false,
                    false,
                    false);
        }

        // Unpaused monitors start fresh rather than staying frozen in PAUSED.
        HealthState effectiveState = previous == HealthState.PAUSED ? HealthState.PENDING : previous;
        if (outcome == CheckOutcome.SUCCESS) {
            return onHealthy(previous, effectiveState);
        }
        return onFailureOrDegraded(previous, effectiveState, snapshot.consecutiveFailures());
    }

    private static TransitionResult onHealthy(HealthState previous, HealthState effectiveState) {
        if (effectiveState == HealthState.CONFIRMED_DOWN) {
            return new TransitionResult(
                    previous, HealthState.RECOVERED, 0, true, false, true, true, false);
        }
        return new TransitionResult(
                previous, HealthState.UP, 0, previous != HealthState.UP, false, false, false, false);
    }

    private static TransitionResult onFailureOrDegraded(
            HealthState previous,
            HealthState effectiveState,
            int currentFailures) {
        if (effectiveState == HealthState.CONFIRMED_DOWN) {
            int nextFailures = Math.min(MAX_CONSECUTIVE_FAILURES, Math.max(FAILURE_THRESHOLD, currentFailures) + 1);
            return new TransitionResult(
                    previous, HealthState.CONFIRMED_DOWN, nextFailures, false, false, false, false, false);
        }
        if (effectiveState == HealthState.DEGRADED) {
            int nextFailures = Math.min(MAX_CONSECUTIVE_FAILURES, Math.max(0, currentFailures) + 1);
            if (nextFailures >= FAILURE_THRESHOLD) {
                return new TransitionResult(
                        previous, HealthState.CONFIRMED_DOWN, nextFailures, true, true, false, true, false);
            }
            return new TransitionResult(
                    previous, HealthState.DEGRADED, nextFailures, false, false, false, false, true);
        }
        return new TransitionResult(
                previous, HealthState.DEGRADED, 1, previous != HealthState.DEGRADED, false, false, false, true);
    }
}
