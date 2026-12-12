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
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class MonitorService {

    private static final String CACHE_PREFIX = "pulseguard:dash:";
    private static final Duration CACHE_TTL = Duration.ofSeconds(15);
    private static final int KEEP_ALIVE_SECONDS = 600;
    private static final Duration DETAIL_ROLLUP_WINDOW = Duration.ofHours(48);
    private static final TypeReference<List<MonitorSummaryDto>> SUMMARY_LIST_TYPE = new TypeReference<>() {};

    private final MonitorRepository monitorRepository;
    private final UserRepository userRepository;
    private final SsrfGuard ssrfGuard;
    private final AesGcmCryptoService cryptoService;
    private final StringRedisTemplate redisTemplate;
    private final JsonMapper jsonMapper;
    private final SchemaBaselineRepository baselineRepository;
    private final CheckRollupRepository rollupRepository;

    public MonitorService(
            MonitorRepository monitorRepository,
            UserRepository userRepository,
            SsrfGuard ssrfGuard,
            AesGcmCryptoService cryptoService,
            StringRedisTemplate redisTemplate,
            JsonMapper jsonMapper,
            SchemaBaselineRepository baselineRepository,
            CheckRollupRepository rollupRepository) {
        this.monitorRepository = monitorRepository;
        this.userRepository = userRepository;
        this.ssrfGuard = ssrfGuard;
        this.cryptoService = cryptoService;
        this.redisTemplate = redisTemplate;
        this.jsonMapper = jsonMapper;
        this.baselineRepository = baselineRepository;
        this.rollupRepository = rollupRepository;
    }

    @Transactional(readOnly = true)
    public List<MonitorSummaryDto> list(UUID userId, HealthState state, PresetMode presetMode) {
        String key = CACHE_PREFIX + userId;
        List<MonitorSummaryDto> all = readCache(key);
        if (all == null) {
            all = monitorRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                    .map(MonitorSummaryDto::from).toList();
            writeCache(key, all);
        }
        return all.stream()
                .filter(m -> state == null || m.healthState() == state)
                .filter(m -> presetMode == null || m.presetMode() == presetMode)
                .toList();
    }

    @Transactional(readOnly = true)
    public MonitorDetailDto get(UUID userId, UUID monitorId) {
        MonitorEntity m = findOwned(userId, monitorId);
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
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
        if (monitorRepository.countByUserId(userId) >= user.getMonitorQuota()) {
            throw new PulseGuardException(ErrorCode.QUOTA_EXCEEDED,
                    "Monitor quota exceeded (" + user.getMonitorQuota() + " max)");
        }
        if (req.httpMethod() == null) throw validationError("httpMethod", "httpMethod is required");

        Instant now = Instant.now();
        MonitorEntity m = new MonitorEntity(
                userId, "", "", req.httpMethod(), null, null, List.of(), PresetMode.STANDARD,
                60, 1500, 8000, true, HealthState.PENDING, 0, false, now, now);
        applyChanges(m, req.name() == null ? "" : req.name(), req.targetUrl() == null ? "" : req.targetUrl(),
                req.httpMethod(), req.requestBody(), req.headers(), req.presetMode(), req.intervalSeconds(),
                req.degradedLatencyMs(), req.timeoutMs(), req.driftDetectionEnabled(), null, now);
        MonitorEntity saved = monitorRepository.save(m);
        evictCache(userId);
        return MonitorDetailDto.from(saved);
    }

    @Transactional
    public MonitorDetailDto update(UUID userId, UUID monitorId, UpdateMonitorRequest req) {
        MonitorEntity m = findOwned(userId, monitorId);
        Instant now = Instant.now();
        applyChanges(m, req.name(), req.targetUrl(), req.httpMethod(), req.requestBody(), req.headers(),
                req.presetMode(), req.intervalSeconds(), req.degradedLatencyMs(), req.timeoutMs(),
                req.driftDetectionEnabled(), req.paused(), now);
        MonitorEntity saved = monitorRepository.save(m);
        evictCache(userId);
        return MonitorDetailDto.from(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID monitorId) {
        MonitorEntity m = findOwned(userId, monitorId);
        monitorRepository.delete(m);
        evictCache(userId);
    }

    private void applyChanges(
            MonitorEntity m, String rawName, String rawUrl, HttpMethod method, String body,
            Map<String, String> headers, PresetMode preset, Integer interval, Integer degradedMs,
            Integer timeoutMs, Boolean driftEnabled, Boolean paused, Instant now) {
        if (rawName != null) m.setName(normalizeName(rawName));
        if (rawUrl != null) {
            String trimmedUrl = rawUrl.trim();
            ssrfGuard.validateAndResolve(trimmedUrl);
            m.setTargetUrl(trimmedUrl);
        }
        HttpMethod nextMethod = method != null ? method : m.getHttpMethod();
        m.setHttpMethod(nextMethod);
        m.setRequestBody(resolveBody(nextMethod, body, m.getRequestBody()));
        if (headers != null) {
            m.setEncryptedHeaders(cryptoService.encryptJsonMap(headers));
            m.setHeaderNamesPreview(headers.isEmpty() ? List.of() : headers.keySet().stream().map(String::trim).toList());
        }
        PresetMode nextPreset = preset != null ? preset : m.getPresetMode();
        m.setPresetMode(nextPreset);
        m.setIntervalSeconds(nextPreset == PresetMode.KEEP_ALIVE_10M
                ? KEEP_ALIVE_SECONDS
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

    private MonitorEntity findOwned(UUID userId, UUID monitorId) {
        return monitorRepository.findByIdAndUserId(monitorId, userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Monitor not found"));
    }

    private static void applyPauseToggle(MonitorEntity m, boolean pause, Instant now) {
        if (pause) {
            m.setPaused(true);
            m.setHealthState(HealthState.PAUSED);
            m.setLeaseUntil(null);
        } else if (m.isPaused()) {
            m.setPaused(false);
            m.setHealthState(HealthState.PENDING);
            m.setConsecutiveFailures(0);
            m.setNextCheckAt(now);
            m.setLeaseUntil(null);
        }
    }

    private static String normalizeName(String rawName) {
        String trimmed = rawName.trim();
        if (trimmed.length() < 2 || trimmed.length() > 120) {
            throw validationError("name", "Must be between 2 and 120 characters");
        }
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

    private List<MonitorSummaryDto> readCache(String key) {
        ValueOperations<String, String> ops = redisTemplate == null ? null : redisTemplate.opsForValue();
        if (ops == null) return null;
        try {
            String raw = ops.get(key);
            return raw == null || raw.isBlank() ? null : jsonMapper.readValue(raw, SUMMARY_LIST_TYPE);
        } catch (DataAccessException | JacksonException ex) {
            return null;
        }
    }

    private void writeCache(String key, List<MonitorSummaryDto> summaries) {
        ValueOperations<String, String> ops = redisTemplate == null ? null : redisTemplate.opsForValue();
        if (ops == null) return;
        try {
            ops.set(key, jsonMapper.writeValueAsString(summaries), CACHE_TTL);
        } catch (DataAccessException | JacksonException ignored) {
        }
    }

    private void evictCache(UUID userId) {
        if (redisTemplate == null) return;
        try {
            redisTemplate.delete(CACHE_PREFIX + userId);
        } catch (DataAccessException ignored) {
        }
    }
}
