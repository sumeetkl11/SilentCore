package com.pulseguard.alert;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AlertChannelRepository extends JpaRepository<AlertChannelEntity, UUID> {

    List<AlertChannelEntity> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<AlertChannelEntity> findByUserIdAndEnabledTrue(UUID userId);

    Optional<AlertChannelEntity> findByIdAndUserId(UUID id, UUID userId);

    List<AlertChannelEntity> findByWorkspaceIdOrderByCreatedAtDesc(UUID workspaceId);

    List<AlertChannelEntity> findByWorkspaceIdAndEnabledTrue(UUID workspaceId);

    Optional<AlertChannelEntity> findByIdAndWorkspaceId(UUID id, UUID workspaceId);
}
