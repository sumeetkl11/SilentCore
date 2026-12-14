package com.pulseguard.workspace;

import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class WorkspaceAccessService {

    public static final String HEADER_WORKSPACE_ID = "X-Workspace-Id";

    public record WorkspaceAccess(WorkspaceEntity workspace, WorkspaceRole role) {
        public UUID workspaceId() {
            return workspace.getId();
        }
    }

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final UserRepository userRepository;

    public WorkspaceAccessService(
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository memberRepository,
            UserRepository userRepository) {
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public WorkspaceEntity ensurePersonalWorkspace(UUID userId) {
        if (userId == null) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "User not found");
        }
        return workspaceRepository.findFirstByOwnerUserIdAndPersonalTrue(userId).orElseGet(() -> {
            UserEntity user = userRepository.findById(userId)
                    .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
            String prefix = user.getDisplayName().length() <= 68
                    ? user.getDisplayName()
                    : user.getDisplayName().substring(0, 68);
            Instant now = Instant.now();
            WorkspaceEntity ws = workspaceRepository.save(
                    new WorkspaceEntity(prefix + " Personal", userId, true, now));
            memberRepository.save(new WorkspaceMemberEntity(ws.getId(), userId, WorkspaceRole.OWNER, now));
            return ws;
        });
    }

    @Transactional
    public WorkspaceAccess resolveWorkspace(UUID userId, UUID requestedWorkspaceId, WorkspaceRole minRole) {
        if (userId == null) {
            throw new PulseGuardException(ErrorCode.NOT_FOUND, "User not found");
        }
        if (requestedWorkspaceId == null) {
            WorkspaceEntity personal = ensurePersonalWorkspace(userId);
            return new WorkspaceAccess(personal, WorkspaceRole.OWNER);
        }
        WorkspaceMemberEntity member = memberRepository.findByWorkspaceIdAndUserId(requestedWorkspaceId, userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Workspace not found"));
        if (!member.getRole().atLeast(minRole)) {
            throw new PulseGuardException(
                    ErrorCode.ACCESS_DENIED,
                    "Requires " + minRole.name() + " role in this workspace");
        }
        WorkspaceEntity ws = workspaceRepository.findById(requestedWorkspaceId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Workspace not found"));
        return new WorkspaceAccess(ws, member.getRole());
    }

    @Transactional(readOnly = true)
    public WorkspaceRole requireResourceRole(UUID userId, UUID workspaceId, WorkspaceRole minRole) {
        if (workspaceId == null) {
            return WorkspaceRole.OWNER;
        }
        WorkspaceMemberEntity member = memberRepository.findByWorkspaceIdAndUserId(workspaceId, userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Resource not found"));
        if (!member.getRole().atLeast(minRole)) {
            throw new PulseGuardException(
                    ErrorCode.ACCESS_DENIED,
                    "Requires " + minRole.name() + " role in this workspace");
        }
        return member.getRole();
    }

    public static UUID parseWorkspaceHeader(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(header.trim());
        } catch (IllegalArgumentException ex) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Invalid X-Workspace-Id header");
        }
    }
}
