package com.pulseguard.chaos;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Thread-safe, per-user bounded LRU in-memory state holder for the controllable Chaos Simulator target.
 */
@Service
public class ChaosStateService {

    public static final int MAX_USERS = 1024;

    public enum ChaosMode {
        HEALTHY_JSON,
        HTTP_500,
        LATENCY_3S,
        SCHEMA_BREAK_MISSING_FIELD,
        SCHEMA_BREAK_TYPE_FLIP,
        NON_JSON_HTML
    }

    public record ChaosSnapshot(
            ChaosMode mode,
            Instant updatedAt,
            long totalHits,
            Instant lastHitAt,
            Integer lastStatusCode,
            Integer lastLatencyMs) {
    }

    private static final class UserChaosState {
        private ChaosMode mode = ChaosMode.HEALTHY_JSON;
        private Instant updatedAt;
        private long totalHits;
        private Instant lastHitAt;
        private Integer lastStatusCode;
        private Integer lastLatencyMs;

        private UserChaosState(Instant initialUpdatedAt) {
            this.updatedAt = initialUpdatedAt;
        }

        private synchronized ChaosSnapshot snapshot() {
            return new ChaosSnapshot(mode, updatedAt, totalHits, lastHitAt, lastStatusCode, lastLatencyMs);
        }

        private synchronized ChaosSnapshot setMode(ChaosMode nextMode, Instant now) {
            this.mode = nextMode;
            this.updatedAt = now;
            return snapshot();
        }

        private synchronized ChaosSnapshot recordHit(int statusCode, int latencyMs, Instant now) {
            this.totalHits++;
            this.lastHitAt = now;
            this.lastStatusCode = statusCode;
            this.lastLatencyMs = latencyMs;
            return snapshot();
        }
    }

    private final Clock clock;
    private final String baseTargetEndpointUrl;
    private final UserChaosState legacyState;
    private final Map<UUID, UserChaosState> userStates = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, UserChaosState> eldest) {
            return size() > MAX_USERS;
        }
    };

    @Autowired
    public ChaosStateService(
            @Value("${pulseguard.chaos.target-url:http://localhost:${server.port:8080}/api/v1/chaos/target}")
            String targetEndpointUrl) {
        this(Clock.systemUTC(), targetEndpointUrl);
    }

    ChaosStateService(Clock clock, String targetEndpointUrl) {
        this.clock = clock;
        String normalized = targetEndpointUrl == null ? "" : targetEndpointUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        this.baseTargetEndpointUrl = normalized;
        this.legacyState = new UserChaosState(clock.instant());
    }

    public ChaosSnapshot current() {
        return legacyState.snapshot();
    }

    public ChaosSnapshot current(UUID userId) {
        return stateFor(userId).snapshot();
    }

    public ChaosSnapshot setMode(ChaosMode mode) {
        Objects.requireNonNull(mode, "mode must not be null");
        return legacyState.setMode(mode, clock.instant());
    }

    public ChaosSnapshot setMode(UUID userId, ChaosMode mode) {
        Objects.requireNonNull(mode, "mode must not be null");
        return stateFor(userId).setMode(mode, clock.instant());
    }

    public ChaosSnapshot recordHit(int statusCode, int latencyMs) {
        return legacyState.recordHit(statusCode, latencyMs, clock.instant());
    }

    public ChaosSnapshot recordHit(UUID userId, int statusCode, int latencyMs) {
        return stateFor(userId).recordHit(statusCode, latencyMs, clock.instant());
    }

    public String targetEndpointUrl() {
        return baseTargetEndpointUrl;
    }

    public String targetEndpointUrl(UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        return baseTargetEndpointUrl + "/" + userId;
    }

    public int trackedUserCount() {
        synchronized (userStates) {
            return userStates.size();
        }
    }

    private UserChaosState stateFor(UUID userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        synchronized (userStates) {
            UserChaosState existing = userStates.get(userId);
            if (existing != null) {
                return existing;
            }
            UserChaosState created = new UserChaosState(clock.instant());
            userStates.put(userId, created);
            return created;
        }
    }
}
