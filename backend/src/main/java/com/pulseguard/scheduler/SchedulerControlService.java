package com.pulseguard.scheduler;

import com.pulseguard.checker.LeaseWorker;
import com.pulseguard.monitor.MonitorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages per-user global scheduler pause/resume settings and exposes the LeaseWorker pause probe.
 */
@Service
public class SchedulerControlService implements LeaseWorker.SchedulerPauseProbe {

    public record SchedulerStatusResponse(boolean schedulerEnabled, long activeMonitors, Instant updatedAt) {
    }

    public record SchedulerUpdateResponse(boolean schedulerEnabled, Instant updatedAt) {
    }

    private final SchedulerSettingRepository schedulerSettingRepository;
    private final MonitorRepository monitorRepository;

    public SchedulerControlService(
            SchedulerSettingRepository schedulerSettingRepository,
            MonitorRepository monitorRepository) {
        this.schedulerSettingRepository = schedulerSettingRepository;
        this.monitorRepository = monitorRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSchedulerEnabled(UUID userId) {
        return schedulerSettingRepository.findById(userId)
                .map(SchedulerSettingEntity::isSchedulerEnabled)
                .orElse(true);
    }

    @Transactional(readOnly = true)
    public SchedulerStatusResponse getStatus(UUID userId) {
        Optional<SchedulerSettingEntity> setting = schedulerSettingRepository.findById(userId);
        boolean enabled = setting.map(SchedulerSettingEntity::isSchedulerEnabled).orElse(true);
        Instant updatedAt = setting.map(SchedulerSettingEntity::getUpdatedAt).orElseGet(Instant::now);
        long activeMonitors = monitorRepository.findAllByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(m -> !m.isPaused())
                .count();
        return new SchedulerStatusResponse(enabled, activeMonitors, updatedAt);
    }

    @Transactional
    public SchedulerUpdateResponse updateStatus(UUID userId, boolean schedulerEnabled) {
        Instant now = Instant.now();
        SchedulerSettingEntity entity = schedulerSettingRepository.findById(userId)
                .map(existing -> {
                    existing.update(schedulerEnabled, now);
                    return existing;
                })
                .orElseGet(() -> new SchedulerSettingEntity(userId, schedulerEnabled, now));
        SchedulerSettingEntity saved = schedulerSettingRepository.save(entity);
        return new SchedulerUpdateResponse(saved.isSchedulerEnabled(), saved.getUpdatedAt());
    }
}
