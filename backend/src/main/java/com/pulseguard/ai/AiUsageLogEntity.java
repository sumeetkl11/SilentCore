package com.pulseguard.ai;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "ai_usage_logs")
public class AiUsageLogEntity {

    public enum OperationType {
        DRIFT_EXPLAIN,
        INCIDENT_EMBED,
        SIMILARITY_QUERY,
        ASSISTANT_CHAT
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "incident_id")
    private UUID incidentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, length = 24)
    private OperationType operationType;

    @Column(name = "model_name", nullable = false, length = 64)
    private String modelName;

    @Column(name = "prompt_tokens", nullable = false)
    private int promptTokens;

    @Column(name = "completion_tokens", nullable = false)
    private int completionTokens;

    @Column(name = "latency_ms", nullable = false)
    private int latencyMs;

    @Column(name = "cache_hit", nullable = false)
    private boolean cacheHit;

    @Column(name = "estimated_cost_usd", nullable = false, precision = 10, scale = 6)
    private BigDecimal estimatedCostUsd;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AiUsageLogEntity() {
    }

    public AiUsageLogEntity(
            UUID userId,
            UUID incidentId,
            OperationType operationType,
            String modelName,
            int promptTokens,
            int completionTokens,
            int latencyMs,
            boolean cacheHit,
            BigDecimal estimatedCostUsd,
            Instant createdAt) {
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.incidentId = incidentId;
        this.operationType = Objects.requireNonNull(operationType, "operationType must not be null");
        this.modelName = Objects.requireNonNull(modelName, "modelName must not be null");
        this.promptTokens = Math.max(0, promptTokens);
        this.completionTokens = Math.max(0, completionTokens);
        this.latencyMs = Math.max(0, latencyMs);
        this.cacheHit = cacheHit;
        this.estimatedCostUsd = estimatedCostUsd == null ? BigDecimal.ZERO : estimatedCostUsd;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getIncidentId() { return incidentId; }
    public OperationType getOperationType() { return operationType; }
    public String getModelName() { return modelName; }
    public int getPromptTokens() { return promptTokens; }
    public int getCompletionTokens() { return completionTokens; }
    public int getLatencyMs() { return latencyMs; }
    public boolean isCacheHit() { return cacheHit; }
    public BigDecimal getEstimatedCostUsd() { return estimatedCostUsd; }
    public Instant getCreatedAt() { return createdAt; }
}
