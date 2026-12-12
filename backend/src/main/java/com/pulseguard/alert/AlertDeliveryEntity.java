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
@Table(name = "alert_deliveries")
public class AlertDeliveryEntity {

    public enum DeliveryStatus { SENT, SUPPRESSED_COOLDOWN, FAILED, CIRCUIT_OPEN }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "incident_id", nullable = false)
    private UUID incidentId;

    @Column(name = "alert_channel_id", nullable = false)
    private UUID alertChannelId;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_status", nullable = false, length = 20)
    private DeliveryStatus deliveryStatus;

    @Column(name = "detail", length = 500)
    private String detail;

    @Column(name = "attempted_at", nullable = false, updatable = false)
    private Instant attemptedAt;

    protected AlertDeliveryEntity() {
    }

    public AlertDeliveryEntity(
            UUID incidentId,
            UUID alertChannelId,
            DeliveryStatus deliveryStatus,
            String detail,
            Instant attemptedAt) {
        this.incidentId = incidentId;
        this.alertChannelId = alertChannelId;
        this.deliveryStatus = deliveryStatus;
        this.detail = detail;
        this.attemptedAt = attemptedAt;
    }

    public UUID getId() { return id; }
    public UUID getIncidentId() { return incidentId; }
    public UUID getAlertChannelId() { return alertChannelId; }
    public DeliveryStatus getDeliveryStatus() { return deliveryStatus; }
    public String getDetail() { return detail; }
    public Instant getAttemptedAt() { return attemptedAt; }
}
