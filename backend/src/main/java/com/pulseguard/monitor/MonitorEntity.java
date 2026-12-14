package com.pulseguard.monitor;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "monitors")
public class MonitorEntity {

    public enum HttpMethod {
        GET, POST
    }

    public enum PresetMode {
        STANDARD, KEEP_ALIVE_10M
    }

    public enum HealthState {
        UP, DEGRADED, CONFIRMED_DOWN, RECOVERED, PAUSED, PENDING
    }

    public record JourneyStep(
            String name, String targetUrl, String httpMethod, String requestBody, Integer expectedStatus) {
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "workspace_id")
    private UUID workspaceId;

    @Column(name = "group_id")
    private UUID groupId;

    @Column(name = "role_label", length = 40)
    private String roleLabel;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "target_url", nullable = false, length = 2048)
    private String targetUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "http_method", nullable = false, length = 10)
    private HttpMethod httpMethod;

    @Column(name = "request_body", columnDefinition = "TEXT")
    private String requestBody;

    @Column(name = "encrypted_headers")
    private byte[] encryptedHeaders;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "header_names_preview", nullable = false)
    private List<String> headerNamesPreview = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "preset_mode", nullable = false, length = 20)
    private PresetMode presetMode = PresetMode.STANDARD;

    @Column(name = "interval_seconds", nullable = false)
    private int intervalSeconds;

    @Column(name = "degraded_latency_ms", nullable = false)
    private int degradedLatencyMs = 1500;

    @Column(name = "timeout_ms", nullable = false)
    private int timeoutMs = 8000;

    @Column(name = "drift_detection_enabled", nullable = false)
    private boolean driftDetectionEnabled = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "health_state", nullable = false, length = 20)
    private HealthState healthState = HealthState.PENDING;

    @Column(name = "consecutive_failures", nullable = false)
    private int consecutiveFailures;

    @Column(name = "ssl_days_remaining")
    private Integer sslDaysRemaining;

    @Column(name = "ssl_issuer", length = 160)
    private String sslIssuer;

    @Column(name = "ssl_expires_at")
    private Instant sslExpiresAt;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "journey_steps_json")
    private List<JourneyStep> journeySteps;

    @Column(nullable = false)
    private boolean paused;

    @Column(name = "next_check_at", nullable = false)
    private Instant nextCheckAt;

    @Column(name = "lease_until")
    private Instant leaseUntil;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MonitorEntity() {
    }

    public MonitorEntity(
            UUID userId,
            String name,
            String targetUrl,
            HttpMethod httpMethod,
            String requestBody,
            byte[] encryptedHeaders,
            List<String> headerNamesPreview,
            PresetMode presetMode,
            int intervalSeconds,
            int degradedLatencyMs,
            int timeoutMs,
            boolean driftDetectionEnabled,
            HealthState healthState,
            int consecutiveFailures,
            boolean paused,
            Instant nextCheckAt,
            Instant now) {
        this.userId = userId;
        this.name = name;
        this.targetUrl = targetUrl;
        this.httpMethod = httpMethod;
        this.requestBody = requestBody;
        this.encryptedHeaders = encryptedHeaders == null ? null : encryptedHeaders.clone();
        this.headerNamesPreview = headerNamesPreview == null ? new ArrayList<>() : new ArrayList<>(headerNamesPreview);
        this.presetMode = presetMode;
        this.intervalSeconds = intervalSeconds;
        this.degradedLatencyMs = degradedLatencyMs;
        this.timeoutMs = timeoutMs;
        this.driftDetectionEnabled = driftDetectionEnabled;
        this.healthState = healthState;
        this.consecutiveFailures = consecutiveFailures;
        this.paused = paused;
        this.nextCheckAt = nextCheckAt;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getWorkspaceId() { return workspaceId; }
    public UUID getGroupId() { return groupId; }
    public String getRoleLabel() { return roleLabel; }
    public String getName() { return name; }
    public String getTargetUrl() { return targetUrl; }
    public HttpMethod getHttpMethod() { return httpMethod; }
    public String getRequestBody() { return requestBody; }
    public byte[] getEncryptedHeaders() { return encryptedHeaders == null ? null : encryptedHeaders.clone(); }
    public List<String> getHeaderNamesPreview() { return List.copyOf(headerNamesPreview); }
    public PresetMode getPresetMode() { return presetMode; }
    public int getIntervalSeconds() { return intervalSeconds; }
    public int getDegradedLatencyMs() { return degradedLatencyMs; }
    public int getTimeoutMs() { return timeoutMs; }
    public boolean isDriftDetectionEnabled() { return driftDetectionEnabled; }
    public HealthState getHealthState() { return healthState; }
    public int getConsecutiveFailures() { return consecutiveFailures; }
    public Integer getSslDaysRemaining() { return sslDaysRemaining; }
    public String getSslIssuer() { return sslIssuer; }
    public Instant getSslExpiresAt() { return sslExpiresAt; }
    public List<JourneyStep> getJourneySteps() { return journeySteps == null ? List.of() : List.copyOf(journeySteps); }
    public boolean isPaused() { return paused; }
    public Instant getNextCheckAt() { return nextCheckAt; }
    public Instant getLeaseUntil() { return leaseUntil; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public void setGroupId(UUID groupId) { this.groupId = groupId; }
    public void setRoleLabel(String roleLabel) { this.roleLabel = roleLabel; }
    public void setName(String name) { this.name = name; }
    public void setTargetUrl(String targetUrl) { this.targetUrl = targetUrl; }
    public void setHttpMethod(HttpMethod httpMethod) { this.httpMethod = httpMethod; }
    public void setRequestBody(String requestBody) { this.requestBody = requestBody; }
    public void setEncryptedHeaders(byte[] encryptedHeaders) {
        this.encryptedHeaders = encryptedHeaders == null ? null : encryptedHeaders.clone();
    }
    public void setHeaderNamesPreview(List<String> names) {
        this.headerNamesPreview = names == null ? new ArrayList<>() : new ArrayList<>(names);
    }
    public void setPresetMode(PresetMode presetMode) { this.presetMode = presetMode; }
    public void setIntervalSeconds(int intervalSeconds) { this.intervalSeconds = intervalSeconds; }
    public void setDegradedLatencyMs(int degradedLatencyMs) { this.degradedLatencyMs = degradedLatencyMs; }
    public void setTimeoutMs(int timeoutMs) { this.timeoutMs = timeoutMs; }
    public void setDriftDetectionEnabled(boolean driftDetectionEnabled) {
        this.driftDetectionEnabled = driftDetectionEnabled;
    }
    public void setHealthState(HealthState healthState) { this.healthState = healthState; }
    public void setConsecutiveFailures(int consecutiveFailures) { this.consecutiveFailures = consecutiveFailures; }
    public void setSslDaysRemaining(Integer sslDaysRemaining) { this.sslDaysRemaining = sslDaysRemaining; }
    public void setSslIssuer(String sslIssuer) { this.sslIssuer = sslIssuer; }
    public void setSslExpiresAt(Instant sslExpiresAt) { this.sslExpiresAt = sslExpiresAt; }
    public void setJourneySteps(List<JourneyStep> journeySteps) {
        this.journeySteps = (journeySteps == null || journeySteps.isEmpty()) ? null : new ArrayList<>(journeySteps);
    }
    public void setPaused(boolean paused) { this.paused = paused; }
    public void setNextCheckAt(Instant nextCheckAt) { this.nextCheckAt = nextCheckAt; }
    public void setLeaseUntil(Instant leaseUntil) { this.leaseUntil = leaseUntil; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
