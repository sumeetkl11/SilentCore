package com.pulseguard.incident;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "incidents")
public class IncidentEntity {

    public enum IncidentKind { DOWNTIME, SCHEMA_DRIFT, SSL_EXPIRY }
    public enum IncidentSeverity { INFO, WARNING, BREAKING, CRITICAL }
    public enum IncidentStatus { OPEN, ACKNOWLEDGED, RESOLVED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "monitor_id", nullable = false)
    private UUID monitorId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "workspace_id")
    private UUID workspaceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 24)
    private IncidentKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false, length = 16)
    private IncidentSeverity severity;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private IncidentStatus status = IncidentStatus.OPEN;

    @Column(name = "summary", nullable = false, length = 280)
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "structural_diff")
    private JsonNode structuralDiff;

    @JdbcTypeCode(SqlTypes.JSON)
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "candidate_schema_ast")
    private JsonNode candidateSchemaAst;

    @JdbcTypeCode(SqlTypes.JSON)
    @Convert(converter = JsonNodeConverter.class)
    @Column(name = "ai_explanation")
    private JsonNode aiExplanation;

    @Column(name = "resolution_note", length = 2000)
    private String resolutionNote;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    protected IncidentEntity() {
    }

    public IncidentEntity(
            UUID monitorId,
            UUID userId,
            IncidentKind kind,
            IncidentSeverity severity,
            String summary,
            JsonNode structuralDiff,
            JsonNode candidateSchemaAst,
            IncidentStatus status,
            String resolutionNote,
            Instant openedAt,
            Instant resolvedAt) {
        this.monitorId = monitorId;
        this.userId = userId;
        this.kind = kind;
        this.severity = severity;
        this.summary = summary;
        this.structuralDiff = structuralDiff;
        this.candidateSchemaAst = candidateSchemaAst;
        this.status = status;
        this.resolutionNote = resolutionNote;
        this.openedAt = openedAt;
        this.resolvedAt = resolvedAt;
    }

    public UUID getId() { return id; }
    public UUID getMonitorId() { return monitorId; }
    public UUID getUserId() { return userId; }
    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public IncidentKind getKind() { return kind; }
    public IncidentSeverity getSeverity() { return severity; }
    public IncidentStatus getStatus() { return status; }
    public String getSummary() { return summary; }
    public JsonNode getStructuralDiff() { return structuralDiff; }
    public JsonNode getCandidateSchemaAst() { return candidateSchemaAst; }
    public JsonNode getAiExplanation() { return aiExplanation; }
    public String getResolutionNote() { return resolutionNote; }
    public Instant getOpenedAt() { return openedAt; }
    public Instant getResolvedAt() { return resolvedAt; }

    public void updateActiveDetails(
            IncidentSeverity severity,
            String summary,
            JsonNode structuralDiff,
            JsonNode candidateSchemaAst) {
        this.severity = severity;
        this.summary = summary;
        this.structuralDiff = structuralDiff;
        this.candidateSchemaAst = candidateSchemaAst;
    }

    public void acknowledge() {
        if (this.status == IncidentStatus.OPEN) {
            this.status = IncidentStatus.ACKNOWLEDGED;
        }
    }

    public void resolve(String note, Instant when) {
        if (this.status != IncidentStatus.RESOLVED) {
            this.status = IncidentStatus.RESOLVED;
            this.resolvedAt = when;
        }
        if (note != null) {
            this.resolutionNote = note;
        }
    }

    public void attachAiExplanation(JsonNode aiExplanation) {
        this.aiExplanation = aiExplanation;
    }

    // Explicit Jackson 3 converter avoids Hibernate picking transitive Jackson 2 when both sit on classpath.
    @Converter
    static class JsonNodeConverter implements AttributeConverter<JsonNode, String> {
        private static final JsonMapper MAPPER = JsonMapper.builder().build();

        @Override
        public String convertToDatabaseColumn(JsonNode attribute) {
            return attribute == null ? null : MAPPER.writeValueAsString(attribute);
        }

        @Override
        public JsonNode convertToEntityAttribute(String dbData) {
            return (dbData == null || dbData.isBlank()) ? null : MAPPER.readTree(dbData);
        }
    }
}
