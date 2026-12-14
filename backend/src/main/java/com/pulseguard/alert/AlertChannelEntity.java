package com.pulseguard.alert;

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
@Table(name = "alert_channels")
public class AlertChannelEntity {

    public enum ChannelType { RESEND_EMAIL, WEBHOOK }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "workspace_id")
    private UUID workspaceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel_type", nullable = false, length = 16)
    private ChannelType channelType;

    @Column(name = "destination", nullable = false, length = 512)
    private String destination;

    @Column(name = "cooldown_minutes", nullable = false)
    private int cooldownMinutes = 15;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AlertChannelEntity() {
    }

    public AlertChannelEntity(
            UUID userId,
            ChannelType channelType,
            String destination,
            int cooldownMinutes,
            boolean enabled,
            Instant createdAt) {
        this.userId = userId;
        this.channelType = channelType;
        this.destination = destination;
        this.cooldownMinutes = cooldownMinutes;
        this.enabled = enabled;
        this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public UUID getWorkspaceId() { return workspaceId; }
    public void setWorkspaceId(UUID workspaceId) { this.workspaceId = workspaceId; }
    public ChannelType getChannelType() { return channelType; }
    public String getDestination() { return destination; }
    public int getCooldownMinutes() { return cooldownMinutes; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
}
