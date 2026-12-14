package com.pulseguard.ai;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Array;
import org.hibernate.annotations.JavaType;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.type.SqlTypes;
import org.hibernate.type.descriptor.java.FloatJavaType;
import org.hibernate.type.descriptor.java.FloatPrimitiveArrayJavaType;
import org.hibernate.type.descriptor.jdbc.ArrayJdbcType;
import org.hibernate.type.descriptor.jdbc.JdbcType;
import org.hibernate.type.descriptor.jdbc.JdbcTypeIndicators;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "incident_memories")
public class IncidentMemoryEntity {

    public static final int EMBEDDING_DIMENSIONS = 768;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "incident_id", nullable = false, unique = true)
    private UUID incidentId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "workspace_id")
    private UUID workspaceId;

    @Column(name = "memory_text", nullable = false, length = 3000)
    private String memoryText;

    @JavaType(PgVectorJavaType.class)
    @Array(length = EMBEDDING_DIMENSIONS)
    @Column(name = "embedding", nullable = false)
    private float[] embedding;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected IncidentMemoryEntity() {
    }

    public IncidentMemoryEntity(
            UUID incidentId,
            UUID userId,
            String memoryText,
            float[] embedding,
            Instant createdAt) {
        this.incidentId = Objects.requireNonNull(incidentId, "incidentId must not be null");
        this.userId = Objects.requireNonNull(userId, "userId must not be null");
        this.memoryText = Objects.requireNonNull(memoryText, "memoryText must not be null");
        this.embedding = validateEmbedding(embedding);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    public void updateMemory(String memoryText, float[] embedding) {
        this.memoryText = Objects.requireNonNull(memoryText, "memoryText must not be null");
        this.embedding = validateEmbedding(embedding);
    }

    public UUID getId() { return id; }
    public UUID getIncidentId() { return incidentId; }
    public UUID getUserId() { return userId; }
    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public String getMemoryText() { return memoryText; }
    public float[] getEmbedding() { return embedding == null ? null : embedding.clone(); }
    public Instant getCreatedAt() { return createdAt; }

    private static float[] validateEmbedding(float[] vector) {
        if (vector == null || vector.length != EMBEDDING_DIMENSIONS) {
            throw new IllegalArgumentException("Embedding vector must have length " + EMBEDDING_DIMENSIONS);
        }
        return vector.clone();
    }

    // Uses native pgvector on PostgreSQL and standard FLOAT ARRAY on H2 across @DataJpaTest and @SpringBootTest.
    public static class PgVectorJavaType extends FloatPrimitiveArrayJavaType {
        public PgVectorJavaType() {
            super(FloatJavaType.INSTANCE);
        }

        @Override
        public JdbcType getRecommendedJdbcType(JdbcTypeIndicators indicators) {
            if (indicators.getDialect() instanceof PostgreSQLDialect) {
                return indicators.getJdbcType(SqlTypes.VECTOR);
            }
            return new ArrayJdbcType(indicators.getJdbcType(SqlTypes.FLOAT));
        }
    }
}
