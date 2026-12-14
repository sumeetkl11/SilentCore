package com.pulseguard.workspace;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "workspace_deploy_keys")
public class WorkspaceDeployKeyEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(nullable = false, length = 80)
    private String label;

    @Column(name = "key_prefix", nullable = false, length = 16)
    private String keyPrefix;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, length = 64, unique = true, columnDefinition = "char(64)")
    private String tokenHash;

    @Column(name = "created_by_user_id", nullable = false)
    private UUID createdByUserId;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WorkspaceDeployKeyEntity() {
    }

    public WorkspaceDeployKeyEntity(
            UUID workspaceId, String label, String keyPrefix, String tokenHash, UUID createdByUserId, Instant createdAt) {
        this.workspaceId = workspaceId;
        this.label = label;
        this.keyPrefix = keyPrefix;
        this.tokenHash = tokenHash;
        this.createdByUserId = createdByUserId;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getWorkspaceId() { return workspaceId; }
    public String getLabel() { return label; }
    public String getKeyPrefix() { return keyPrefix; }
    public String getTokenHash() { return tokenHash; }
    public UUID getCreatedByUserId() { return createdByUserId; }
    public Instant getLastUsedAt() { return lastUsedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setLastUsedAt(Instant lastUsedAt) { this.lastUsedAt = lastUsedAt; }
}
