package com.pulseguard.checker;

import com.pulseguard.checker.CheckResultEntity.CheckOutcome;
import com.pulseguard.checker.CheckResultEntity.DriftSeverity;
import com.pulseguard.drift.SchemaAstNode;
import com.pulseguard.drift.SchemaDriftClassifier;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.monitor.MonitorEntity.HealthState;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Kafka topic constants, value-free event payloads, and check/rollup history DTOs.
 */
public final class CheckEvents {

    public static final String TOPIC_CHECK_RESULTS = "pulseguard.check.results";
    public static final String TOPIC_STATE_ALERTS = "pulseguard.state.alerts";
    public static final String TOPIC_DRIFT_EVENTS = "pulseguard.drift.events";

    private CheckEvents() {
    }

    public record CheckResultEvent(
            UUID eventId,
            UUID monitorId,
            UUID userId,
            Instant checkedAt,
            Integer statusCode,
            int latencyMs,
            Integer sslDaysRemaining,
            CheckOutcome outcome,
            String errorCode,
            SchemaAstNode inferredSampleAst,
            boolean nonJsonBody,
            String sslIssuer,
            Instant sslExpiresAt,
            String probeRegion
    ) {
        public CheckResultEvent(
                UUID eventId, UUID monitorId, UUID userId, Instant checkedAt,
                Integer statusCode, int latencyMs, Integer sslDaysRemaining,
                CheckOutcome outcome, String errorCode, SchemaAstNode inferredSampleAst) {
            this(eventId, monitorId, userId, checkedAt, statusCode, latencyMs, sslDaysRemaining,
                    outcome, errorCode, inferredSampleAst, false, null, null, "PRIMARY");
        }

        public CheckResultEvent(
                UUID eventId, UUID monitorId, UUID userId, Instant checkedAt,
                Integer statusCode, int latencyMs, Integer sslDaysRemaining,
                CheckOutcome outcome, String errorCode, SchemaAstNode inferredSampleAst, boolean nonJsonBody) {
            this(eventId, monitorId, userId, checkedAt, statusCode, latencyMs, sslDaysRemaining,
                    outcome, errorCode, inferredSampleAst, nonJsonBody, null, null, "PRIMARY");
        }
    }

    public record StateAlertEvent(
            UUID eventId,
            UUID incidentId,
            UUID monitorId,
            UUID userId,
            String monitorName,
            String transition,
            IncidentSeverity severity,
            String summary,
            Instant occurredAt
    ) {
    }

    public record DriftEvent(
            UUID eventId,
            UUID incidentId,
            UUID monitorId,
            UUID userId,
            String monitorName,
            SchemaDriftClassifier.DriftSeverity driftSeverity,
            String diffFingerprint,
            List<SchemaDriftClassifier.StructuralDiffItem> changes,
            Instant occurredAt
    ) {
    }

    public record CheckResultDto(
            Long id,
            UUID monitorId,
            Integer statusCode,
            int latencyMs,
            CheckOutcome outcome,
            DriftSeverity driftSeverity,
            String errorCode,
            Instant checkedAt,
            String probeRegion
    ) {
        public static CheckResultDto from(CheckResultEntity entity) {
            return new CheckResultDto(
                    entity.getId(),
                    entity.getMonitorId(),
                    entity.getStatusCode(),
                    entity.getLatencyMs(),
                    entity.getOutcome(),
                    entity.getDriftSeverity(),
                    entity.getErrorCode(),
                    entity.getCheckedAt(),
                    entity.getProbeRegion());
        }
    }

    public record CheckRollupDto(
            Instant bucketHour,
            int totalChecks,
            int successChecks,
            double uptimePercent,
            int p95LatencyMs
    ) {
        public static CheckRollupDto from(CheckRollupEntity entity) {
            double pct = Math.round((entity.getSuccessChecks() * 10_000.0) / entity.getTotalChecks()) / 100.0;
            return new CheckRollupDto(
                    entity.getBucketHour(),
                    entity.getTotalChecks(),
                    entity.getSuccessChecks(),
                    pct,
                    entity.getP95LatencyMs());
        }
    }

    public record CheckExecutionDto(
            CheckResultDto checkResult,
            HealthState healthState,
            DriftSeverity driftSeverity
    ) {
    }
}
