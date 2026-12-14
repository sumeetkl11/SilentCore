package com.pulseguard.workspace;

import com.pulseguard.checker.CheckEvents.CheckExecutionDto;
import com.pulseguard.checker.CheckResultEntity.DriftSeverity;
import com.pulseguard.checker.LeaseWorker;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorRepository;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class DeployCanaryService {

    public record CreateDeployKeyRequest(String label) {}
    public record CreatedDeployKeyDto(UUID id, String label, String keyPrefix, String rawToken, Instant createdAt) {}
    public record DeployKeySummaryDto(UUID id, String label, String keyPrefix, Instant lastUsedAt, Instant createdAt) {}
    public record CanaryRequest(UUID monitorId, UUID groupId) {}
    public record CanaryMonitorResult(
            UUID monitorId, String name, String healthState, String driftSeverity, int latencyMs, boolean passed) {}
    public record CanaryResponse(UUID workspaceId, boolean passed, Instant executedAt, List<CanaryMonitorResult> results) {}

    private final WorkspaceDeployKeyRepository keyRepository;
    private final WorkspaceAccessService accessService;
    private final WorkspaceActivityService activityService;
    private final MonitorRepository monitorRepository;
    private final LeaseWorker leaseWorker;
    private final SecureRandom random = new SecureRandom();

    public DeployCanaryService(
            WorkspaceDeployKeyRepository keyRepository,
            WorkspaceAccessService accessService,
            WorkspaceActivityService activityService,
            MonitorRepository monitorRepository,
            LeaseWorker leaseWorker) {
        this.keyRepository = keyRepository;
        this.accessService = accessService;
        this.activityService = activityService;
        this.monitorRepository = monitorRepository;
        this.leaseWorker = leaseWorker;
    }

    @Transactional(readOnly = true)
    public List<DeployKeySummaryDto> listKeys(UUID userId, UUID workspaceId) {
        accessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.OWNER);
        return keyRepository.findByWorkspaceIdOrderByCreatedAtDesc(workspaceId).stream()
                .map(k -> new DeployKeySummaryDto(k.getId(), k.getLabel(), k.getKeyPrefix(), k.getLastUsedAt(), k.getCreatedAt()))
                .toList();
    }

    @Transactional
    public CreatedDeployKeyDto createKey(UUID userId, UUID workspaceId, String rawLabel) {
        accessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.OWNER);
        String label = (rawLabel == null || rawLabel.isBlank()) ? "CI/CD Deploy Gate" : rawLabel.trim();
        if (label.length() > 80) label = label.substring(0, 80);

        byte[] buf = new byte[24];
        random.nextBytes(buf);
        String rawToken = "pg_dk_" + Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        String prefix = rawToken.substring(0, Math.min(12, rawToken.length()));
        Instant now = Instant.now();
        WorkspaceDeployKeyEntity entity = keyRepository.save(new WorkspaceDeployKeyEntity(
                workspaceId, label, prefix, sha256(rawToken), userId, now));
        return new CreatedDeployKeyDto(entity.getId(), entity.getLabel(), entity.getKeyPrefix(), rawToken, entity.getCreatedAt());
    }

    @Transactional
    public void revokeKey(UUID userId, UUID workspaceId, UUID keyId) {
        accessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.OWNER);
        WorkspaceDeployKeyEntity key = keyRepository.findByIdAndWorkspaceId(keyId, workspaceId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Deploy key not found"));
        keyRepository.delete(key);
    }

    @Transactional
    public CanaryResponse runCanary(String rawDeployKey, CanaryRequest request) {
        if (rawDeployKey == null || rawDeployKey.isBlank()) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Missing X-Deploy-Key header");
        }
        String hash = sha256(rawDeployKey.trim());
        WorkspaceDeployKeyEntity key = keyRepository.findByTokenHash(hash)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid deploy key"));
        key.setLastUsedAt(Instant.now());
        keyRepository.save(key);

        List<MonitorEntity> candidates = selectTargets(key.getWorkspaceId(), request);
        if (candidates.isEmpty()) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "No matching active monitors in workspace");
        }

        List<CanaryMonitorResult> results = new ArrayList<>();
        boolean allPassed = true;
        for (MonitorEntity m : candidates.stream().limit(10).toList()) {
            CheckExecutionDto exec = leaseWorker.checkNow(key.getCreatedByUserId(), m.getId());
            boolean healthy = exec.healthState() == HealthState.UP || exec.healthState() == HealthState.RECOVERED;
            boolean driftOk = exec.driftSeverity() == DriftSeverity.NONE || exec.driftSeverity() == DriftSeverity.LEARNING;
            boolean passed = healthy && driftOk;
            if (!passed) allPassed = false;
            results.add(new CanaryMonitorResult(
                    m.getId(), m.getName(), exec.healthState().name(),
                    exec.driftSeverity().name(), exec.checkResult().latencyMs(), passed));
        }

        activityService.record(key.getWorkspaceId(), null, ActionType.CANARY_RUN,
                "Canary check (" + results.size() + " monitors): " + (allPassed ? "PASSED" : "FAILED"));
        return new CanaryResponse(key.getWorkspaceId(), allPassed, Instant.now(), results);
    }

    private List<MonitorEntity> selectTargets(UUID wsId, CanaryRequest req) {
        List<MonitorEntity> all = monitorRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(wsId).stream()
                .filter(m -> !m.isPaused())
                .toList();
        if (req == null) return all;
        if (req.monitorId() != null) return all.stream().filter(m -> req.monitorId().equals(m.getId())).toList();
        if (req.groupId() != null) return all.stream().filter(m -> req.groupId().equals(m.getGroupId())).toList();
        return all;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
