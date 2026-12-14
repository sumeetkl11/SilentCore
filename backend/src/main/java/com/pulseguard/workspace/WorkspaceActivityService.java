package com.pulseguard.workspace;

import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceDtos.ActivityLogDto;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class WorkspaceActivityService {

    private static final int DEFAULT_LIMIT = 50;

    private final WorkspaceActivityLogRepository activityRepository;
    private final UserRepository userRepository;

    public WorkspaceActivityService(
            WorkspaceActivityLogRepository activityRepository,
            UserRepository userRepository) {
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void record(UUID workspaceId, UUID actorUserId, ActionType actionType, String summary) {
        if (workspaceId == null || actionType == null || summary == null || summary.isBlank()) {
            return;
        }
        String trimmed = summary.trim();
        if (trimmed.length() > 280) {
            trimmed = trimmed.substring(0, 280);
        }
        activityRepository.save(new WorkspaceActivityLogEntity(
                workspaceId, actorUserId, actionType, trimmed, Instant.now()));
    }

    @Transactional(readOnly = true)
    public List<ActivityLogDto> listRecent(UUID workspaceId) {
        List<WorkspaceActivityLogEntity> rows = activityRepository.findByWorkspaceIdOrderByOccurredAtDesc(
                workspaceId, PageRequest.of(0, DEFAULT_LIMIT));
        if (rows.isEmpty()) {
            return List.of();
        }
        Set<UUID> actorIds = rows.stream()
                .map(WorkspaceActivityLogEntity::getActorUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> names = userRepository.findAllById(actorIds).stream()
                .collect(Collectors.toMap(UserEntity::getId, UserEntity::getDisplayName, (a, b) -> a));

        return rows.stream()
                .map(r -> new ActivityLogDto(
                        r.getId(),
                        r.getActorUserId(),
                        r.getActorUserId() != null ? names.getOrDefault(r.getActorUserId(), "Member") : "System",
                        r.getActionType(),
                        r.getSummary(),
                        r.getOccurredAt()))
                .toList();
    }
}
