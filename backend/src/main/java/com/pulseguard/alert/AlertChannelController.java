package com.pulseguard.alert;

import com.pulseguard.alert.AlertChannelEntity.ChannelType;
import com.pulseguard.alert.AlertDtos.AlertChannelDto;
import com.pulseguard.alert.AlertDtos.AlertPayload;
import com.pulseguard.alert.AlertDtos.CreateAlertChannelRequest;
import com.pulseguard.alert.AlertDtos.DispatchResult;
import com.pulseguard.alert.AlertDtos.TestAlertResponse;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.SecurityActor;
import com.pulseguard.common.SsrfGuard;
import com.pulseguard.common.TelemetryMeters;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/v1/alert-channels")
public class AlertChannelController {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final int DEFAULT_COOLDOWN_MINUTES = 15;

    private final AlertChannelRepository channelRepository;
    private final SsrfGuard ssrfGuard;
    private final ResendEmailClient resendEmailClient;
    private final WebhookAlertClient webhookAlertClient;
    private final TelemetryMeters telemetryMeters;
    private final WorkspaceAccessService workspaceAccessService;

    public AlertChannelController(
            AlertChannelRepository channelRepository,
            SsrfGuard ssrfGuard,
            ResendEmailClient resendEmailClient,
            WebhookAlertClient webhookAlertClient,
            TelemetryMeters telemetryMeters,
            WorkspaceAccessService workspaceAccessService) {
        this.channelRepository = channelRepository;
        this.ssrfGuard = ssrfGuard;
        this.resendEmailClient = resendEmailClient;
        this.webhookAlertClient = webhookAlertClient;
        this.telemetryMeters = telemetryMeters;
        this.workspaceAccessService = workspaceAccessService;
    }

    @GetMapping
    @Transactional
    public List<AlertChannelDto> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader) {
        UUID wsId = workspaceAccessService.resolveWorkspace(
                SecurityActor.currentUserId(jwt), WorkspaceAccessService.parseWorkspaceHeader(wsHeader), WorkspaceRole.VIEWER).workspaceId();
        return channelRepository.findByWorkspaceIdOrderByCreatedAtDesc(wsId).stream()
                .map(AlertChannelDto::from)
                .toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<AlertChannelDto> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @Valid @RequestBody CreateAlertChannelRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        UUID wsId = workspaceAccessService.resolveWorkspace(
                userId, WorkspaceAccessService.parseWorkspaceHeader(wsHeader), WorkspaceRole.EDITOR).workspaceId();
        String destination = validateDestination(request.channelType(), request.destination());
        int cooldown = request.cooldownMinutes() != null ? request.cooldownMinutes() : DEFAULT_COOLDOWN_MINUTES;
        if (cooldown < 5 || cooldown > 1440) {
            throw validation("cooldownMinutes", "cooldownMinutes must be between 5 and 1440");
        }
        AlertChannelEntity channel = new AlertChannelEntity(
                userId, request.channelType(), destination, cooldown, true, Instant.now());
        channel.setWorkspaceId(wsId);
        AlertChannelEntity saved = channelRepository.save(channel);
        return ResponseEntity.status(HttpStatus.CREATED).body(AlertChannelDto.from(saved));
    }

    @PostMapping("/{id}/test")
    public TestAlertResponse test(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id) {
        UUID userId = SecurityActor.currentUserId(jwt);
        AlertChannelEntity channel = findOwned(userId, WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id, WorkspaceRole.EDITOR);
        AlertPayload sample = new AlertPayload(
                null, UUID.randomUUID(), userId, "SilentCore Test Channel",
                "TEST", "INFO", "Test notification from SilentCore", Instant.now());
        DispatchResult result = channel.getChannelType() == ChannelType.RESEND_EMAIL
                ? resendEmailClient.send(channel.getDestination(), sample)
                : webhookAlertClient.send(channel.getDestination(), sample);
        telemetryMeters.recordAlert(channel.getChannelType().name(), result.status().name());
        return new TestAlertResponse(result.status(), result.detail());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id) {
        AlertChannelEntity channel = findOwned(
                SecurityActor.currentUserId(jwt), WorkspaceAccessService.parseWorkspaceHeader(wsHeader), id, WorkspaceRole.EDITOR);
        channelRepository.delete(channel);
    }

    private AlertChannelEntity findOwned(UUID userId, UUID workspaceId, UUID id, WorkspaceRole minRole) {
        AlertChannelEntity ch = channelRepository.findById(id)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Alert channel not found"));
        if (workspaceId != null && !workspaceId.equals(ch.getWorkspaceId())) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Alert channel not found");
        }
        if (ch.getWorkspaceId() != null) {
            workspaceAccessService.requireResourceRole(userId, ch.getWorkspaceId(), minRole);
        } else if (!userId.equals(ch.getUserId())) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "Alert channel not found");
        }
        return ch;
    }

    private String validateDestination(ChannelType type, String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        if (type == ChannelType.RESEND_EMAIL) {
            if (trimmed.length() > 254 || !EMAIL_PATTERN.matcher(trimmed).matches()) {
                throw validation("destination", "Valid email address (<= 254 chars) required for RESEND_EMAIL");
            }
            return trimmed.toLowerCase();
        }
        URI resolved = ssrfGuard.validateAndResolve(trimmed);
        if (!"https".equalsIgnoreCase(resolved.getScheme())) {
            throw validation("destination", "WEBHOOK destination must use https://");
        }
        return trimmed;
    }

    private static PulseGuardException validation(String field, String detail) {
        return new PulseGuardException(ErrorCode.VALIDATION_FAILED, detail, Map.of(field, detail));
    }
}
