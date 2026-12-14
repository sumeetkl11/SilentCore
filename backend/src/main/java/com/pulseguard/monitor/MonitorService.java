package com.pulseguard.monitor;

import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.checker.CheckEvents.CheckRollupDto;
import com.pulseguard.checker.CheckRollupRepository;
import com.pulseguard.common.AesGcmCryptoService;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.SsrfGuard;
import com.pulseguard.drift.BaselineController.SchemaBaselineDto;
import com.pulseguard.drift.SchemaBaselineRepository;
import com.pulseguard.monitor.MonitorDtos.CreateMonitorRequest;
import com.pulseguard.monitor.MonitorDtos.MonitorDetailDto;
import com.pulseguard.monitor.MonitorDtos.MonitorSummaryDto;
import com.pulseguard.monitor.MonitorDtos.UpdateMonitorRequest;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorEntity.HttpMethod;
import com.pulseguard.monitor.MonitorEntity.PresetMode;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceActivityService;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class MonitorService {

    private static final int KEEP_ALIVE_SECONDS = 600;
    private static final Duration DETAIL_ROLLUP_WINDOW = Duration.ofHours(48);

    private final MonitorRepository monitorRepository;
    private final UserRepository userRepository;
    private final SsrfGuard ssrfGuard;
    private final AesGcmCryptoService cryptoService;
    private final MonitorCacheHelper cacheHelper;
    private final SchemaBaselineRepository baselineRepository;
    private final CheckRollupRepository rollupRepository;
    private final WorkspaceAccessService workspaceAccessService;
    private final WorkspaceActivityService activityService;

    public MonitorService(
            MonitorRepository monitorRepository,
            UserRepository userRepository,
            SsrfGuard ssrfGuard,
            AesGcmCryptoService cryptoService,
            MonitorCacheHelper cacheHelper,
            SchemaBaselineRepository baselineRepository,
            CheckRollupRepository rollupRepository,
            WorkspaceAccessService workspaceAccessService,
            WorkspaceActivityService activityService) {
        this.monitorRepository = monitorRepository;
        this.userRepository = userRepository;
        this.ssrfGuard = ssrfGuard;
        this.cryptoService = cryptoService;
        this.cacheHelper = cacheHelper;
        this.baselineRepository = baselineRepository;
        this.rollupRepository = rollupRepository;
        this.workspaceAccessService = workspaceAccessService;
        this.activityService = activityService;
    }

    @Transactional
    public List<MonitorSummaryDto> list(UUID userId, HealthState state, PresetMode presetMode) {
        return listInWorkspace(userId, null, state, presetMode);
    }

    @Transactional
    public List<MonitorSummaryDto> listInWorkspace(UUID userId, UUID workspaceId, HealthState state, PresetMode presetMode) {
        var access = workspaceAccessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.VIEWER);
        UUID wsId = access.workspaceId();
        String cacheKey = MonitorCacheHelper.cacheKey(
                wsId, access.workspace().isPersonal() ? access.workspace().getOwnerUserId() : null);
        List<MonitorSummaryDto> all = cacheHelper.read(cacheKey);
        if (all == null) {
            all = monitorRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(wsId).stream()
                    .map(MonitorSummaryDto::from).toList();
            cacheHelper.write(cacheKey, all);
        }
        return all.stream()
                .filter(m -> state == null || m.healthState() == state)
                .filter(m -> presetMode == null || m.presetMode() == presetMode)
                .toList();
    }

    @Transactional(readOnly = true)
    public MonitorDetailDto get(UUID userId, UUID monitorId) {
        return getInWorkspace(userId, null, monitorId);
    }

    @Transactional(readOnly = true)
    public MonitorDetailDto getInWorkspace(UUID userId, UUID workspaceId, UUID monitorId) {
        MonitorEntity m = findInWorkspace(userId, workspaceId, monitorId, WorkspaceRole.VIEWER);
        SchemaBaselineDto baseline = baselineRepository.findByMonitorIdAndActiveTrue(monitorId)
                .map(SchemaBaselineDto::from).orElse(null);
        List<CheckRollupDto> rollups = rollupRepository
                .findByMonitorIdAndBucketHourGreaterThanEqualOrderByBucketHourAsc(
                        monitorId, Instant.now().minus(DETAIL_ROLLUP_WINDOW))
                .stream().map(CheckRollupDto::from).toList();
        return MonitorDetailDto.from(m, baseline, rollups);
    }

    @Transactional
    public MonitorDetailDto create(UUID userId, CreateMonitorRequest req) {
        return createInWorkspace(userId, null, req);
    }

    @Transactional
    public MonitorDetailDto createInWorkspace(UUID userId, UUID workspaceId, CreateMonitorRequest req) {
        UUID wsId = workspaceAccessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.EDITOR).workspaceId();
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
        if (monitorRepository.countByWorkspaceId(wsId) >= user.getMonitorQuota()) {
            throw new PulseGuardException(ErrorCode.QUOTA_EXCEEDED, "Monitor quota exceeded (" + user.getMonitorQuota() + " max)");
        }
        if (req.httpMethod() == null) throw validationError("httpMethod", "httpMethod is required");

        Instant now = Instant.now();
        MonitorEntity m = new MonitorEntity(
                userId, "", "", req.httpMethod(), null, null, List.of(), PresetMode.STANDARD,
                60, 1500, 8000, true, HealthState.PENDING, 0, false, now, now);
        m.setWorkspaceId(wsId);
        applyChanges(m, req.name() == null ? "" : req.name(), req.targetUrl() == null ? "" : req.targetUrl(),
                req.httpMethod(), req.requestBody(), req.headers(), req.presetMode(), req.intervalSeconds(),
                req.degradedLatencyMs(), req.timeoutMs(), req.driftDetectionEnabled(), null, now);
        MonitorEntity saved = monitorRepository.save(m);
        cacheHelper.evict(wsId, userId);
        activityService.record(wsId, userId, ActionType.MONITOR_CREATED, "Created monitor " + saved.getName());
        return MonitorDetailDto.from(saved);
    }

    @Transactional
    public MonitorDetailDto update(UUID userId, UUID monitorId, UpdateMonitorRequest req) {
        return updateInWorkspace(userId, null, monitorId, req);
    }

    @Transactional
    public MonitorDetailDto updateInWorkspace(UUID userId, UUID workspaceId, UUID monitorId, UpdateMonitorRequest req) {
        MonitorEntity m = findInWorkspace(userId, workspaceId, monitorId, WorkspaceRole.EDITOR);
        Instant now = Instant.now();
        applyChanges(m, req.name(), req.targetUrl(), req.httpMethod(), req.requestBody(), req.headers(),
                req.presetMode(), req.intervalSeconds(), req.degradedLatencyMs(), req.timeoutMs(),
                req.driftDetectionEnabled(), req.paused(), now);
        MonitorEntity saved = monitorRepository.save(m);
        cacheHelper.evict(saved.getWorkspaceId(), userId);
        activityService.record(saved.getWorkspaceId(), userId, ActionType.MONITOR_UPDATED, "Updated monitor " + saved.getName());
        return MonitorDetailDto.from(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID monitorId) {
        deleteInWorkspace(userId, null, monitorId);
    }

    @Transactional
    public void deleteInWorkspace(UUID userId, UUID workspaceId, UUID monitorId) {
        MonitorEntity m = findInWorkspace(userId, workspaceId, monitorId, WorkspaceRole.EDITOR);
        monitorRepository.delete(m);
        cacheHelper.evict(m.getWorkspaceId(), userId);
        activityService.record(m.getWorkspaceId(), userId, ActionType.MONITOR_DELETED, "Deleted monitor " + m.getName());
    }

    private MonitorEntity findInWorkspace(UUID userId, UUID workspaceId, UUID monitorId, WorkspaceRole minRole) {
        MonitorEntity m = monitorRepository.findById(monitorId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found"));
        if (workspaceId != null) {
            if (!workspaceId.equals(m.getWorkspaceId())) throw new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found");
            workspaceAccessService.requireResourceRole(userId, workspaceId, minRole);
            return m;
        }
        if (m.getWorkspaceId() != null) {
            workspaceAccessService.requireResourceRole(userId, m.getWorkspaceId(), minRole);
            return m;
        }
        if (!userId.equals(m.getUserId())) throw new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found");
        return m;
    }

    private void applyChanges(
            MonitorEntity m, String rawName, String rawUrl, HttpMethod method, String body,
            Map<String, String> headers, PresetMode preset, Integer interval, Integer degradedMs,
            Integer timeoutMs, Boolean driftEnabled, Boolean paused, Instant now) {
        if (rawName != null) m.setName(normalizeName(rawName));
        if (rawUrl != null) { String trimmedUrl = rawUrl.trim(); ssrfGuard.validateAndResolve(trimmedUrl); m.setTargetUrl(trimmedUrl); }
        HttpMethod nextMethod = method != null ? method : m.getHttpMethod();
        m.setHttpMethod(nextMethod);
        m.setRequestBody(resolveBody(nextMethod, body, m.getRequestBody()));
        if (headers != null) {
            m.setEncryptedHeaders(cryptoService.encryptJsonMap(headers));
            m.setHeaderNamesPreview(headers.isEmpty() ? List.of() : headers.keySet().stream().map(String::trim).toList());
        }
        PresetMode nextPreset = preset != null ? preset : m.getPresetMode();
        m.setPresetMode(nextPreset);
        m.setIntervalSeconds(nextPreset == PresetMode.KEEP_ALIVE_10M ? KEEP_ALIVE_SECONDS
                : requireRange("intervalSeconds", interval != null ? interval : m.getIntervalSeconds(), 30, 86400));
        int nextDegraded = requireRange("degradedLatencyMs", degradedMs != null ? degradedMs : m.getDegradedLatencyMs(), 100, 9500);
        int nextTimeout = requireRange("timeoutMs", timeoutMs != null ? timeoutMs : m.getTimeoutMs(), 500, 10000);
        if (nextDegraded >= nextTimeout) throw validationError("degradedLatencyMs", "Must be less than timeoutMs");
        m.setDegradedLatencyMs(nextDegraded);
        m.setTimeoutMs(nextTimeout);
        if (driftEnabled != null) m.setDriftDetectionEnabled(driftEnabled);
        if (paused != null) applyPauseToggle(m, paused, now);
        m.setUpdatedAt(now);
    }

    private static void applyPauseToggle(MonitorEntity m, boolean pause, Instant now) {
        if (pause) { m.setPaused(true); m.setHealthState(HealthState.PAUSED); m.setLeaseUntil(null); return; }
        if (m.isPaused()) {
            m.setPaused(false); m.setHealthState(HealthState.PENDING);
            m.setConsecutiveFailures(0); m.setNextCheckAt(now); m.setLeaseUntil(null);
        }
    }

    private static String normalizeName(String rawName) {
        String trimmed = rawName.trim();
        if (trimmed.length() < 2 || trimmed.length() > 120) throw validationError("name", "Must be between 2 and 120 characters");
        return trimmed;
    }

    private static String resolveBody(HttpMethod method, String incoming, String existing) {
        if (incoming == null) return method == HttpMethod.POST ? existing : null;
        if (incoming.isBlank()) return null;
        if (method != HttpMethod.POST) throw validationError("requestBody", "Allowed only when httpMethod is POST");
        if (incoming.length() > 16384) throw validationError("requestBody", "Max length is 16384 characters");
        return incoming;
    }

    private static int requireRange(String field, int value, int min, int max) {
        if (value < min || value > max) throw validationError(field, field + " must be between " + min + " and " + max);
        return value;
    }

    private static PulseGuardException validationError(String field, String detail) {
        return new PulseGuardException(ErrorCode.VALIDATION_FAILED, detail, Map.of(field, detail));
    }
}
