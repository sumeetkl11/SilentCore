package com.pulseguard.checker;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(
        name = "check_rollups",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_check_rollups_monitor_hour",
                columnNames = {"monitor_id", "bucket_hour"}))
public class CheckRollupEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "monitor_id", nullable = false)
    private UUID monitorId;

    @Column(name = "bucket_hour", nullable = false)
    private Instant bucketHour;

    @Column(name = "total_checks", nullable = false)
    private Integer totalChecks;

    @Column(name = "success_checks", nullable = false)
    private Integer successChecks;

    @Column(name = "p95_latency_ms", nullable = false)
    private Integer p95LatencyMs;

    protected CheckRollupEntity() {
    }

    public CheckRollupEntity(
            UUID monitorId,
            Instant bucketHour,
            int totalChecks,
            int successChecks,
            int p95LatencyMs) {
        this.monitorId = Objects.requireNonNull(monitorId, "monitorId is required");
        this.bucketHour = Objects.requireNonNull(bucketHour, "bucketHour is required")
                .truncatedTo(ChronoUnit.HOURS);
        updateMetrics(totalChecks, successChecks, p95LatencyMs);
    }

    public void updateMetrics(int totalChecks, int successChecks, int p95LatencyMs) {
        if (totalChecks < 1) {
            throw new IllegalArgumentException("totalChecks must be >= 1");
        }
        if (successChecks < 0 || successChecks > totalChecks) {
            throw new IllegalArgumentException("successChecks must be between 0 and totalChecks");
        }
        if (p95LatencyMs < 0) {
            throw new IllegalArgumentException("p95LatencyMs must be >= 0");
        }
        this.totalChecks = totalChecks;
        this.successChecks = successChecks;
        this.p95LatencyMs = p95LatencyMs;
    }

    public Long getId() {
        return id;
    }

    public UUID getMonitorId() {
        return monitorId;
    }

    public Instant getBucketHour() {
        return bucketHour;
    }

    public Integer getTotalChecks() {
        return totalChecks;
    }

    public Integer getSuccessChecks() {
        return successChecks;
    }

    public Integer getP95LatencyMs() {
        return p95LatencyMs;
    }
}
