package com.pulseguard.checker;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "check_results")
public class CheckResultEntity {

    public enum CheckOutcome {
        SUCCESS,
        DEGRADED_LATENCY,
        HTTP_ERROR,
        TIMEOUT,
        NETWORK_ERROR,
        SSRF_BLOCKED,
        BODY_TOO_LARGE
    }

    public enum DriftSeverity {
        NONE,
        LEARNING,
        INFO,
        WARNING,
        BREAKING
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "monitor_id", nullable = false)
    private UUID monitorId;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(name = "latency_ms", nullable = false)
    private Integer latencyMs;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 24)
    private CheckOutcome outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "drift_severity", nullable = false, length = 16)
    private DriftSeverity driftSeverity = DriftSeverity.NONE;

    @Column(name = "error_code", length = 64)
    private String errorCode;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    @Column(name = "probe_region", nullable = false, length = 32)
    private String probeRegion = "PRIMARY";

    protected CheckResultEntity() {
    }

    public CheckResultEntity(
            UUID monitorId,
            Integer statusCode,
            int latencyMs,
            CheckOutcome outcome,
            DriftSeverity driftSeverity,
            String errorCode,
            Instant checkedAt) {
        this.monitorId = Objects.requireNonNull(monitorId, "monitorId is required");
        this.statusCode = statusCode;
        this.latencyMs = Math.clamp(latencyMs, 0, 15_000);
        this.outcome = Objects.requireNonNull(outcome, "outcome is required");
        this.driftSeverity = driftSeverity == null ? DriftSeverity.NONE : driftSeverity;
        this.errorCode = normalizeErrorCode(errorCode);
        this.checkedAt = checkedAt == null ? Instant.now() : checkedAt;
    }

    public Long getId() {
        return id;
    }

    public UUID getMonitorId() {
        return monitorId;
    }

    public Integer getStatusCode() {
        return statusCode;
    }

    public Integer getLatencyMs() {
        return latencyMs;
    }

    public CheckOutcome getOutcome() {
        return outcome;
    }

    public DriftSeverity getDriftSeverity() {
        return driftSeverity;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }

    public String getProbeRegion() {
        return probeRegion;
    }

    public void setProbeRegion(String probeRegion) {
        this.probeRegion = (probeRegion == null || probeRegion.isBlank()) ? "PRIMARY" : probeRegion.trim();
    }

    public void updateDriftSeverity(DriftSeverity driftSeverity) {
        this.driftSeverity = driftSeverity == null ? DriftSeverity.NONE : driftSeverity;
    }

    private static String normalizeErrorCode(String errorCode) {
        if (errorCode == null || errorCode.isBlank()) {
            return null;
        }
        String trimmed = errorCode.trim();
        return trimmed.length() <= 64 ? trimmed : trimmed.substring(0, 64);
    }
}
