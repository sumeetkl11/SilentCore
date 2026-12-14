package com.pulseguard.workspace;

import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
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
import java.util.UUID;

@Entity
@Table(name = "workspace_invites")
public class WorkspaceInviteEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "invited_email", nullable = false, length = 254)
    private String invitedEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private WorkspaceRole role;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(name = "invited_by_user_id", nullable = false)
    private UUID invitedByUserId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WorkspaceInviteEntity() {
    }

    public WorkspaceInviteEntity(
            UUID workspaceId,
            String invitedEmail,
            WorkspaceRole role,
            String tokenHash,
            UUID invitedByUserId,
            Instant expiresAt,
            Instant createdAt) {
        this.workspaceId = workspaceId;
        this.invitedEmail = invitedEmail;
        this.role = role;
        this.tokenHash = tokenHash;
        this.invitedByUserId = invitedByUserId;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getWorkspaceId() { return workspaceId; }
    public String getInvitedEmail() { return invitedEmail; }
    public WorkspaceRole getRole() { return role; }
    public String getTokenHash() { return tokenHash; }
    public UUID getInvitedByUserId() { return invitedByUserId; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getAcceptedAt() { return acceptedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isAccepted() { return acceptedAt != null; }
    public boolean isExpired(Instant now) { return !expiresAt.isAfter(now); }
    public void markAccepted(Instant when) { this.acceptedAt = when; }
}
