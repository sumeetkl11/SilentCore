package com.pulseguard.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkspaceMemberRepository extends JpaRepository<WorkspaceMemberEntity, UUID> {
    List<WorkspaceMemberEntity> findAllByUserIdOrderByJoinedAtAsc(UUID userId);

    List<WorkspaceMemberEntity> findAllByWorkspaceIdOrderByJoinedAtAsc(UUID workspaceId);

    Optional<WorkspaceMemberEntity> findByWorkspaceIdAndUserId(UUID workspaceId, UUID userId);

    long countByWorkspaceId(UUID workspaceId);
}
