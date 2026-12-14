package com.pulseguard.workspace;

import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class WorkspaceDtos {

    private WorkspaceDtos() {
    }

    public record WorkspaceDto(
            UUID id,
            String name,
            boolean personal,
            WorkspaceRole role,
            long memberCount,
            Instant createdAt,
            String publicSlug,
            boolean statusPageEnabled
    ) {
    }

    public record CreateWorkspaceRequest(
            @NotBlank @Size(min = 2, max = 80) String name
    ) {
    }

    public record WorkspaceMemberDto(
            UUID userId,
            String email,
            String displayName,
            WorkspaceRole role,
            Instant joinedAt
    ) {
    }

    public record InviteRequest(
            @NotBlank @Email @Size(min = 5, max = 254) String email,
            @NotNull WorkspaceRole role
    ) {
    }

    public record InviteDto(
            UUID id,
            String inviteToken,
            String invitePath,
            String invitedEmail,
            WorkspaceRole role,
            Instant expiresAt
    ) {
    }

    public record AcceptInviteRequest(
            @NotBlank @Size(min = 16, max = 256) String token
    ) {
    }

    public record UpdateMemberRoleRequest(
            @NotNull WorkspaceRole role
    ) {
    }

    public record ActivityLogDto(
            UUID id,
            UUID actorUserId,
            String actorName,
            ActionType actionType,
            String summary,
            Instant occurredAt
    ) {
    }

    public record MonitorGroupDto(
            UUID id,
            String name,
            String stackType,
            int totalMonitors,
            int upCount,
            int degradedCount,
            int downCount,
            int pendingCount,
            Instant createdAt
    ) {
    }
}
