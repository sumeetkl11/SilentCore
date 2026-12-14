package com.pulseguard.workspace;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "workspace_activity_logs")
public class WorkspaceActivityLogEntity {

    public enum ActionType {
        MONITOR_CREATED,
        MONITOR_UPDATED,
        MONITOR_DELETED,
        BASELINE_PROMOTED,
        INCIDENT_RESOLVED,
        CHAOS_CHANGED,
        GROUP_CREATED,
        MEMBER_INVITED,
        MEMBER_JOINED,
        MEMBER_ROLE_UPDATED,
        MEMBER_REMOVED,
        SCHEDULER_TOGGLED,
        STATUS_PAGE_UPDATED,
        POSTMORTEM_GENERATED,
        CANARY_RUN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "workspace_id", nullable = false)
    private UUID workspaceId;

    @Column(name = "actor_user_id")
    private UUID actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, length = 40)
    private ActionType actionType;

    @Column(nullable = false, length = 280)
    private String summary;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    protected WorkspaceActivityLogEntity() {
    }

    public WorkspaceActivityLogEntity(
            UUID workspaceId,
            UUID actorUserId,
            ActionType actionType,
            String summary,
            Instant occurredAt) {
        this.workspaceId = workspaceId;
        this.actorUserId = actorUserId;
        this.actionType = actionType;
        this.summary = summary;
        this.occurredAt = occurredAt;
    }

    public UUID getId() { return id; }
    public UUID getWorkspaceId() { return workspaceId; }
    public UUID getActorUserId() { return actorUserId; }
    public ActionType getActionType() { return actionType; }
    public String getSummary() { return summary; }
    public Instant getOccurredAt() { return occurredAt; }
}
