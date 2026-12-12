package com.pulseguard.drift;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Versioned value-free JSON schema baseline persisted in schema_baselines.
 */
@Entity
@Table(name = "schema_baselines")
public class SchemaBaselineEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "monitor_id", nullable = false)
    private UUID monitorId;

    @Column(nullable = false)
    private int version;

    @Column(name = "sample_count", nullable = false)
    private int sampleCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "schema_ast", nullable = false)
    private SchemaAstNode schemaAst;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "fingerprint_sha256", nullable = false, length = 64)
    private String fingerprintSha256;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SchemaBaselineEntity() {
    }

    public SchemaBaselineEntity(
            UUID monitorId,
            int version,
            int sampleCount,
            SchemaAstNode schemaAst,
            String fingerprintSha256,
            boolean active,
            Instant now) {
        if (version < 1) {
            throw new IllegalArgumentException("version must be >= 1");
        }
        if (sampleCount < 1 || sampleCount > 5) {
            throw new IllegalArgumentException("sampleCount must be between 1 and 5");
        }
        this.monitorId = Objects.requireNonNull(monitorId, "monitorId is required");
        this.version = version;
        this.sampleCount = sampleCount;
        this.schemaAst = Objects.requireNonNull(schemaAst, "schemaAst is required");
        this.fingerprintSha256 = Objects.requireNonNull(fingerprintSha256, "fingerprintSha256 is required");
        this.active = active;
        this.createdAt = Objects.requireNonNull(now, "createdAt is required");
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getMonitorId() {
        return monitorId;
    }

    public int getVersion() {
        return version;
    }

    public int getSampleCount() {
        return sampleCount;
    }

    public SchemaAstNode getSchemaAst() {
        return schemaAst;
    }

    public String getFingerprintSha256() {
        return fingerprintSha256;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void recordLearningSample(
            SchemaAstNode mergedAst, String nextFingerprintSha256, int nextSampleCount, boolean activate, Instant now) {
        if (nextSampleCount < 1 || nextSampleCount > 5) {
            throw new IllegalArgumentException("sampleCount must be between 1 and 5");
        }
        this.schemaAst = Objects.requireNonNull(mergedAst, "mergedAst is required");
        this.fingerprintSha256 = Objects.requireNonNull(nextFingerprintSha256, "nextFingerprintSha256 is required");
        this.sampleCount = nextSampleCount;
        this.active = activate;
        this.updatedAt = Objects.requireNonNull(now, "updatedAt is required");
    }

    public void deactivate(Instant now) {
        this.active = false;
        this.updatedAt = Objects.requireNonNull(now, "updatedAt is required");
    }
}
