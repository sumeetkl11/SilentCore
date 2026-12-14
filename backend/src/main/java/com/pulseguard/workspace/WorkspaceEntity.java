package com.pulseguard.workspace;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "workspaces")
public class WorkspaceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 80)
    private String name;

    @Column(name = "owner_user_id", nullable = false)
    private UUID ownerUserId;

    @Column(nullable = false)
    private boolean personal;

    @Column(name = "public_slug", length = 64)
    private String publicSlug;

    @Column(name = "status_page_enabled", nullable = false)
    private boolean statusPageEnabled;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected WorkspaceEntity() {
    }

    public WorkspaceEntity(String name, UUID ownerUserId, boolean personal, Instant createdAt) {
        this.name = name;
        this.ownerUserId = ownerUserId;
        this.personal = personal;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public UUID getOwnerUserId() { return ownerUserId; }
    public boolean isPersonal() { return personal; }
    public String getPublicSlug() { return publicSlug; }
    public boolean isStatusPageEnabled() { return statusPageEnabled; }
    public Instant getCreatedAt() { return createdAt; }

    public void setPublicSlug(String publicSlug) { this.publicSlug = publicSlug; }
    public void setStatusPageEnabled(boolean statusPageEnabled) { this.statusPageEnabled = statusPageEnabled; }
}
