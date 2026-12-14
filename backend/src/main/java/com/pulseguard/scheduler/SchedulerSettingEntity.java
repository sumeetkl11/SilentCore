package com.pulseguard.scheduler;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "scheduler_settings")
public class SchedulerSettingEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "workspace_id")
    private UUID workspaceId;

    @Column(name = "scheduler_enabled", nullable = false)
    private boolean schedulerEnabled = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SchedulerSettingEntity() {
    }

    public SchedulerSettingEntity(UUID userId, boolean schedulerEnabled, Instant updatedAt) {
        this.userId = userId;
        this.schedulerEnabled = schedulerEnabled;
        this.updatedAt = updatedAt;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getWorkspaceId() {
        return workspaceId;
    }

    public void setWorkspaceId(UUID workspaceId) {
        this.workspaceId = workspaceId;
    }

    public boolean isSchedulerEnabled() {
        return schedulerEnabled;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void update(boolean schedulerEnabled, Instant updatedAt) {
        this.schedulerEnabled = schedulerEnabled;
        this.updatedAt = updatedAt;
    }
}
