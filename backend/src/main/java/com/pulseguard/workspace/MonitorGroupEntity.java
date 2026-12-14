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
@Table(name = "monitor_groups")
public class MonitorGroupEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "stack_type", nullable = false, length = 32)
    private String stackType = "FULL_STACK";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected MonitorGroupEntity() {
    }

    public MonitorGroupEntity(UUID workspaceId, String name, String stackType, Instant createdAt) {
        this.workspaceId = workspaceId;
        this.name = name;
        this.stackType = stackType;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getWorkspaceId() { return workspaceId; }
    public String getName() { return name; }
    public String getStackType() { return stackType; }
    public Instant getCreatedAt() { return createdAt; }
}
