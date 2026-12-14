package com.pulseguard.alert;

import com.pulseguard.alert.AlertChannelEntity.ChannelType;
import com.pulseguard.alert.AlertDeliveryEntity.DeliveryStatus;
import com.pulseguard.drift.SchemaDriftClassifier;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AlertDtos {

    private AlertDtos() {
    }

    public record CreateAlertChannelRequest(
            @NotNull ChannelType channelType,
            @NotBlank @Size(max = 512) String destination,
            @Min(5) @Max(1440) Integer cooldownMinutes
    ) {
    }

    public record AlertChannelDto(
            UUID id,
            ChannelType channelType,
            String destination,
            int cooldownMinutes,
            boolean enabled,
            Instant createdAt
    ) {
        public static AlertChannelDto from(AlertChannelEntity e) {
            return new AlertChannelDto(
                    e.getId(), e.getChannelType(), e.getDestination(),
                    e.getCooldownMinutes(), e.isEnabled(), e.getCreatedAt());
        }
    }

    public record TestAlertResponse(DeliveryStatus deliveryStatus, String message) {
    }

    public record DispatchResult(DeliveryStatus status, String detail) {
    }

    public record AlertPayload(
            UUID incidentId,
            UUID monitorId,
            UUID userId,
            String monitorName,
            String kind,
            String severity,
            String summary,
            Instant occurredAt,
            String targetUrl,
            Integer statusCode,
            Integer latencyMs,
            List<SchemaDriftClassifier.StructuralDiffItem> driftLines,
            String incidentUrl
    ) {
        /**
         * Backward-compatible 8-arg factory preserving existing call sites.
         */
        public AlertPayload(
                UUID incidentId,
                UUID monitorId,
                UUID userId,
                String monitorName,
                String kind,
                String severity,
                String summary,
                Instant occurredAt
        ) {
            this(incidentId, monitorId, userId, monitorName, kind, severity, summary, occurredAt,
                    null, null, null, null, null);
        }
    }
}
