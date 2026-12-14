package com.pulseguard.alert;

import com.pulseguard.alert.AlertChannelEntity.ChannelType;
import com.pulseguard.alert.AlertDeliveryEntity.DeliveryStatus;
import com.pulseguard.alert.AlertDtos.AlertPayload;
import com.pulseguard.alert.AlertDtos.DispatchResult;
import com.pulseguard.checker.CheckEvents;
import com.pulseguard.checker.CheckEvents.DriftEvent;
import com.pulseguard.checker.CheckEvents.StateAlertEvent;
import com.pulseguard.common.TelemetryMeters;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class AlertConsumer {

    private final AlertChannelRepository channelRepository;
    private final AlertDeliveryRepository deliveryRepository;
    private final CooldownService cooldownService;
    private final ResendEmailClient resendEmailClient;
    private final WebhookAlertClient webhookAlertClient;
    private final TelemetryMeters telemetryMeters;
    private final JsonMapper jsonMapper;
    private final MonitorRepository monitorRepository;
    private final String appBaseUrl;

    public AlertConsumer(
            AlertChannelRepository channelRepository,
            AlertDeliveryRepository deliveryRepository,
            CooldownService cooldownService,
            ResendEmailClient resendEmailClient,
            WebhookAlertClient webhookAlertClient,
            TelemetryMeters telemetryMeters,
            JsonMapper jsonMapper,
            MonitorRepository monitorRepository,
            @Value("${pulseguard.app.base-url:http://localhost:5173}") String appBaseUrl) {
        this.channelRepository = channelRepository;
        this.deliveryRepository = deliveryRepository;
        this.cooldownService = cooldownService;
        this.resendEmailClient = resendEmailClient;
        this.webhookAlertClient = webhookAlertClient;
        this.telemetryMeters = telemetryMeters;
        this.jsonMapper = jsonMapper;
        this.monitorRepository = monitorRepository;
        this.appBaseUrl = normalizeBaseUrl(appBaseUrl);
    }

    @KafkaListener(topics = CheckEvents.TOPIC_STATE_ALERTS, groupId = "pulseguard-alerts")
    public void onStateAlert(String payload) {
        dispatchStateAlert(jsonMapper.readValue(payload, StateAlertEvent.class));
    }

    @KafkaListener(topics = CheckEvents.TOPIC_DRIFT_EVENTS, groupId = "pulseguard-alerts")
    public void onDriftEvent(String payload) {
        dispatchDriftEvent(jsonMapper.readValue(payload, DriftEvent.class));
    }

    public void dispatchStateAlert(StateAlertEvent event) {
        if (event == null || event.userId() == null) return;
        Optional<MonitorEntity> monitorOpt = event.monitorId() == null
                ? Optional.empty() : monitorRepository.findById(event.monitorId());
        String targetUrl = monitorOpt.map(MonitorEntity::getTargetUrl).orElse(null);
        UUID workspaceId = monitorOpt.map(MonitorEntity::getWorkspaceId).orElse(null);

        dispatchWithWorkspace(new AlertPayload(
                event.incidentId(), event.monitorId(), event.userId(), event.monitorName(),
                event.transition(), event.severity().name(), event.summary(), event.occurredAt(),
                targetUrl, null, null, null, buildIncidentUrl(event.incidentId())), workspaceId);
    }

    public void dispatchDriftEvent(DriftEvent event) {
        if (event == null || event.userId() == null) return;
        int changeCount = event.changes() == null ? 0 : event.changes().size();
        String summary = event.driftSeverity().name() + " schema drift detected (" + changeCount + " change(s))";

        Optional<MonitorEntity> monitorOpt = event.monitorId() == null
                ? Optional.empty() : monitorRepository.findById(event.monitorId());
        String targetUrl = monitorOpt.map(MonitorEntity::getTargetUrl).orElse(null);
        UUID workspaceId = monitorOpt.map(MonitorEntity::getWorkspaceId).orElse(null);

        dispatchWithWorkspace(new AlertPayload(
                event.incidentId(), event.monitorId(), event.userId(), event.monitorName(),
                "SCHEMA_DRIFT", event.driftSeverity().name(), summary, event.occurredAt(),
                targetUrl, null, null, event.changes(), buildIncidentUrl(event.incidentId())), workspaceId);
    }

    public void dispatch(AlertPayload alert) {
        UUID wsId = alert.monitorId() == null ? null
                : monitorRepository.findById(alert.monitorId()).map(MonitorEntity::getWorkspaceId).orElse(null);
        dispatchWithWorkspace(alert, wsId);
    }

    private void dispatchWithWorkspace(AlertPayload alert, UUID workspaceId) {
        List<AlertChannelEntity> channels = workspaceId != null
                ? channelRepository.findByWorkspaceIdAndEnabledTrue(workspaceId)
                : channelRepository.findByUserIdAndEnabledTrue(alert.userId());
        if (channels.isEmpty()) {
            return;
        }
        int cooldownMinutes = channels.stream().mapToInt(AlertChannelEntity::getCooldownMinutes).min().orElse(15);
        boolean acquired = cooldownService.tryAcquire(alert.monitorId(), alert.kind(), cooldownMinutes * 60);
        Instant now = Instant.now();

        for (AlertChannelEntity channel : channels) {
            DispatchResult result = acquired
                    ? sendViaChannel(channel, alert)
                    : new DispatchResult(DeliveryStatus.SUPPRESSED_COOLDOWN,
                            "Suppressed by " + cooldownMinutes + "m cooldown");
            telemetryMeters.recordAlert(channel.getChannelType().name(), result.status().name());
            if (alert.incidentId() != null) {
                deliveryRepository.save(new AlertDeliveryEntity(
                        alert.incidentId(), channel.getId(), result.status(), truncate(result.detail(), 500), now));
            }
        }
    }

    private String buildIncidentUrl(UUID incidentId) {
        return incidentId == null ? null : appBaseUrl + "/incidents/" + incidentId;
    }

    private DispatchResult sendViaChannel(AlertChannelEntity channel, AlertPayload alert) {
        return channel.getChannelType() == ChannelType.RESEND_EMAIL
                ? resendEmailClient.send(channel.getDestination(), alert)
                : webhookAlertClient.send(channel.getDestination(), alert);
    }

    private static String normalizeBaseUrl(String raw) {
        String trimmed = (raw == null || raw.isBlank()) ? "http://localhost:5173" : raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
