package com.pulseguard.scheduler;

import com.pulseguard.checker.LeaseWorker;
import com.pulseguard.monitor.MonitorRepository;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceActivityService;
import com.pulseguard.workspace.WorkspaceEntity;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import com.pulseguard.workspace.WorkspaceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class SchedulerControlService implements LeaseWorker.SchedulerPauseProbe {

    public record SchedulerStatusResponse(boolean schedulerEnabled, long activeMonitors, Instant updatedAt) {
    }

    public record SchedulerUpdateResponse(boolean schedulerEnabled, Instant updatedAt) {
    }

    private final SchedulerSettingRepository schedulerSettingRepository;
    private final MonitorRepository monitorRepository;
    private final WorkspaceAccessService workspaceAccessService;
    private final WorkspaceActivityService activityService;
    private final WorkspaceRepository workspaceRepository;

    public SchedulerControlService(
            SchedulerSettingRepository schedulerSettingRepository,
            MonitorRepository monitorRepository,
            WorkspaceAccessService workspaceAccessService,
            WorkspaceActivityService activityService,
            WorkspaceRepository workspaceRepository) {
        this.schedulerSettingRepository = schedulerSettingRepository;
        this.monitorRepository = monitorRepository;
        this.workspaceAccessService = workspaceAccessService;
        this.activityService = activityService;
        this.workspaceRepository = workspaceRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSchedulerEnabled(UUID workspaceId, UUID userId) {
        if (workspaceId != null) {
            Optional<SchedulerSettingEntity> byWorkspace = schedulerSettingRepository.findFirstByWorkspaceId(workspaceId);
            if (byWorkspace.isPresent()) {
                return byWorkspace.get().isSchedulerEnabled();
            }
            boolean isPersonal = workspaceRepository.findById(workspaceId)
                    .map(WorkspaceEntity::isPersonal)
                    .orElse(false);
            if (!isPersonal) {
                return true;
            }
        }
        return userId == null || schedulerSettingRepository.findById(userId)
                .map(SchedulerSettingEntity::isSchedulerEnabled)
                .orElse(true);
    }

    @Transactional(readOnly = true)
    public boolean isSchedulerEnabled(UUID userId) {
        return isSchedulerEnabled(null, userId);
    }

    @Transactional
    public SchedulerStatusResponse getStatus(UUID userId, UUID workspaceId) {
        var access = workspaceAccessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.VIEWER);
        UUID wsId = access.workspaceId();
        Optional<SchedulerSettingEntity> setting = schedulerSettingRepository.findFirstByWorkspaceId(wsId)
                .or(() -> access.workspace().isPersonal() ? schedulerSettingRepository.findById(userId) : Optional.empty());
        boolean enabled = setting.map(SchedulerSettingEntity::isSchedulerEnabled).orElse(true);
        Instant updatedAt = setting.map(SchedulerSettingEntity::getUpdatedAt).orElseGet(Instant::now);
        long byWs = monitorRepository.countByWorkspaceIdAndPausedFalse(wsId);
        long activeMonitors = access.workspace().isPersonal()
                ? Math.max(byWs, monitorRepository.countByUserIdAndPausedFalse(userId))
                : byWs;
        return new SchedulerStatusResponse(enabled, activeMonitors, updatedAt);
    }

    @Transactional
    public SchedulerUpdateResponse updateStatus(UUID userId, UUID workspaceId, boolean schedulerEnabled) {
        var access = workspaceAccessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.EDITOR);
        UUID wsId = access.workspaceId();
        UUID keyId = access.workspace().isPersonal() ? userId : wsId;
        Instant now = Instant.now();
        SchedulerSettingEntity entity = schedulerSettingRepository.findFirstByWorkspaceId(wsId)
                .or(() -> schedulerSettingRepository.findById(keyId))
                .map(existing -> {
                    existing.update(schedulerEnabled, now);
                    existing.setWorkspaceId(wsId);
                    return existing;
                })
                .orElseGet(() -> {
                    SchedulerSettingEntity created = new SchedulerSettingEntity(keyId, schedulerEnabled, now);
                    created.setWorkspaceId(wsId);
                    return created;
                });
        SchedulerSettingEntity saved = schedulerSettingRepository.save(entity);
        activityService.record(wsId, userId, ActionType.SCHEDULER_TOGGLED,
                schedulerEnabled ? "Resumed workspace scheduler" : "Paused workspace scheduler");
        return new SchedulerUpdateResponse(saved.isSchedulerEnabled(), saved.getUpdatedAt());
    }
}
