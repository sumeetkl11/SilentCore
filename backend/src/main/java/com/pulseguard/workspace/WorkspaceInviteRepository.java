package com.pulseguard.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkspaceInviteRepository extends JpaRepository<WorkspaceInviteEntity, UUID> {
    Optional<WorkspaceInviteEntity> findByTokenHash(String tokenHash);

    List<WorkspaceInviteEntity> findAllByWorkspaceIdAndAcceptedAtIsNullOrderByCreatedAtDesc(UUID workspaceId);
}
