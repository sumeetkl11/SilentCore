package com.pulseguard.chaos;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Thread-safe in-memory state holder for the controllable Chaos Simulator target.
 */
@Service
public class ChaosStateService {

    public enum ChaosMode {
        HEALTHY_JSON,
        HTTP_500,
        LATENCY_3S,
        SCHEMA_BREAK_MISSING_FIELD,
        SCHEMA_BREAK_TYPE_FLIP,
        NON_JSON_HTML
    }

    public record ChaosSnapshot(ChaosMode mode, Instant updatedAt) {
    }

    private final Clock clock;
    private final String targetEndpointUrl;
    private final AtomicReference<ChaosSnapshot> state;

    @Autowired
    public ChaosStateService(
            @Value("${pulseguard.chaos.target-url:http://localhost:${server.port:8080}/api/v1/chaos/target}")
            String targetEndpointUrl) {
        this(Clock.systemUTC(), targetEndpointUrl);
    }

    ChaosStateService(Clock clock, String targetEndpointUrl) {
        this.clock = clock;
        this.targetEndpointUrl = targetEndpointUrl;
        this.state = new AtomicReference<>(new ChaosSnapshot(ChaosMode.HEALTHY_JSON, clock.instant()));
    }

    public ChaosSnapshot current() {
        return state.get();
    }

    public ChaosSnapshot setMode(ChaosMode mode) {
        Objects.requireNonNull(mode, "mode must not be null");
        ChaosSnapshot next = new ChaosSnapshot(mode, clock.instant());
        state.set(next);
        return next;
    }

    public String targetEndpointUrl() {
        return targetEndpointUrl;
    }
}
