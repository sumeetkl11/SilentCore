package com.pulseguard.workspace;

import com.pulseguard.alert.ResendEmailClient;
import com.pulseguard.auth.UserEntity;
import com.pulseguard.auth.UserRepository;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.monitor.MonitorEntity;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorRepository;
import com.pulseguard.workspace.WorkspaceActivityLogEntity.ActionType;
import com.pulseguard.workspace.WorkspaceDtos.InviteDto;
import com.pulseguard.workspace.WorkspaceDtos.InviteRequest;
import com.pulseguard.workspace.WorkspaceDtos.MonitorGroupDto;
import com.pulseguard.workspace.WorkspaceDtos.WorkspaceDto;
import com.pulseguard.workspace.WorkspaceDtos.WorkspaceMemberDto;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class WorkspaceService {

    private static final Duration INVITE_TTL = Duration.ofDays(7);

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository memberRepository;
    private final WorkspaceInviteRepository inviteRepository;
    private final MonitorGroupRepository groupRepository;
    private final MonitorRepository monitorRepository;
    private final UserRepository userRepository;
    private final WorkspaceAccessService accessService;
    private final WorkspaceActivityService activityService;
    private final ResendEmailClient emailClient;
    private final String appBaseUrl;
    private final SecureRandom secureRandom = new SecureRandom();

    public WorkspaceService(
            WorkspaceRepository workspaceRepository,
            WorkspaceMemberRepository memberRepository,
            WorkspaceInviteRepository inviteRepository,
            MonitorGroupRepository groupRepository,
            MonitorRepository monitorRepository,
            UserRepository userRepository,
            WorkspaceAccessService accessService,
            WorkspaceActivityService activityService,
            ResendEmailClient emailClient,
            @Value("${pulseguard.app.base-url:http://localhost:5173}") String appBaseUrl) {
        this.workspaceRepository = workspaceRepository;
        this.memberRepository = memberRepository;
        this.inviteRepository = inviteRepository;
        this.groupRepository = groupRepository;
        this.monitorRepository = monitorRepository;
        this.userRepository = userRepository;
        this.accessService = accessService;
        this.activityService = activityService;
        this.emailClient = emailClient;
        this.appBaseUrl = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
    }

    @Transactional
    public List<WorkspaceDto> listWorkspaces(UUID userId) {
        accessService.ensurePersonalWorkspace(userId);
        List<WorkspaceMemberEntity> memberships = memberRepository.findAllByUserIdOrderByJoinedAtAsc(userId);
        Map<UUID, WorkspaceEntity> wsById = workspaceRepository.findAllById(
                        memberships.stream().map(WorkspaceMemberEntity::getWorkspaceId).toList())
                .stream().collect(Collectors.toMap(WorkspaceEntity::getId, w -> w));
        return memberships.stream()
                .filter(m -> wsById.containsKey(m.getWorkspaceId()))
                .map(m -> {
                    WorkspaceEntity ws = wsById.get(m.getWorkspaceId());
                    return new WorkspaceDto(ws.getId(), ws.getName(), ws.isPersonal(), m.getRole(),
                            memberRepository.countByWorkspaceId(ws.getId()), ws.getCreatedAt(),
                            ws.getPublicSlug(), ws.isStatusPageEnabled());
                })
                .toList();
    }

    @Transactional
    public WorkspaceDto createWorkspace(UUID userId, String rawName) {
        accessService.ensurePersonalWorkspace(userId);
        String name = rawName == null ? "" : rawName.trim();
        if (name.length() < 2 || name.length() > 80) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Workspace name must be 2..80 characters");
        }
        Instant now = Instant.now();
        WorkspaceEntity ws = workspaceRepository.save(new WorkspaceEntity(name, userId, false, now));
        memberRepository.save(new WorkspaceMemberEntity(ws.getId(), userId, WorkspaceRole.OWNER, now));
        return new WorkspaceDto(ws.getId(), ws.getName(), false, WorkspaceRole.OWNER, 1L, ws.getCreatedAt(),
                ws.getPublicSlug(), ws.isStatusPageEnabled());
    }

    @Transactional(readOnly = true)
    public List<WorkspaceMemberDto> listMembers(UUID userId, UUID workspaceId) {
        accessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.VIEWER);
        List<WorkspaceMemberEntity> members = memberRepository.findAllByWorkspaceIdOrderByJoinedAtAsc(workspaceId);
        Map<UUID, UserEntity> users = userRepository.findAllById(
                        members.stream().map(WorkspaceMemberEntity::getUserId).toList())
                .stream().collect(Collectors.toMap(UserEntity::getId, u -> u));
        return members.stream().map(m -> {
            UserEntity u = users.get(m.getUserId());
            return new WorkspaceMemberDto(m.getUserId(), u != null ? u.getEmail() : "",
                    u != null ? u.getDisplayName() : "Member", m.getRole(), m.getJoinedAt());
        }).toList();
    }

    @Transactional
    public InviteDto createInvite(UUID userId, UUID workspaceId, InviteRequest req) {
        var access = accessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.OWNER);
        if (access.workspace().isPersonal()) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Create a team workspace before inviting members");
        }
        if (req.role() == WorkspaceRole.OWNER) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Invites must be EDITOR or VIEWER");
        }
        String invitedEmail = req.email().trim().toLowerCase(Locale.ROOT);
        byte[] bytes = new byte[24];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = Instant.now();
        WorkspaceInviteEntity invite = inviteRepository.save(new WorkspaceInviteEntity(
                workspaceId, invitedEmail, req.role(), sha256Hex(rawToken), userId, now.plus(INVITE_TTL), now));
        String invitePath = "/invite/" + rawToken;
        emailClient.sendTransactionalHtml(
                invitedEmail,
                "You're invited to SilentCore workspace: " + access.workspace().getName(),
                "<p>Accept your invite:</p><p><a href=\"" + appBaseUrl + invitePath + "\">Join Workspace</a></p>");
        activityService.record(workspaceId, userId, ActionType.MEMBER_INVITED,
                "Invited " + invitedEmail + " as " + req.role().name());
        return new InviteDto(invite.getId(), rawToken, invitePath, invitedEmail, req.role(), invite.getExpiresAt());
    }

    @Transactional(readOnly = true)
    public WorkspaceDto acceptInvite(UUID userId, String rawToken) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "User not found"));
        String tokenHash = sha256Hex(rawToken == null ? "" : rawToken.trim());
        WorkspaceInviteEntity invite = inviteRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invalid or expired invite"));
        Instant now = Instant.now();
        if (invite.isAccepted() || invite.isExpired(now)) {
            throw new PulseGuardException(ErrorCode.INVALID_CREDENTIALS, "Invite has expired or already been used");
        }
        if (!user.getEmail().equalsIgnoreCase(invite.getInvitedEmail())) {
            throw new PulseGuardException(ErrorCode.ACCESS_DENIED, "This invite was issued for a different email");
        }
        invite.markAccepted(now);
        inviteRepository.save(invite);

        WorkspaceMemberEntity member = memberRepository
                .findByWorkspaceIdAndUserId(invite.getWorkspaceId(), userId)
                .orElseGet(() -> new WorkspaceMemberEntity(invite.getWorkspaceId(), userId, invite.getRole(), now));
        member.setRole(invite.getRole());
        memberRepository.save(member);

        WorkspaceEntity ws = workspaceRepository.findById(invite.getWorkspaceId())
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Workspace not found"));
        activityService.record(ws.getId(), userId, ActionType.MEMBER_JOINED,
                user.getDisplayName() + " joined as " + invite.getRole().name());
        return new WorkspaceDto(ws.getId(), ws.getName(), ws.isPersonal(), member.getRole(),
                memberRepository.countByWorkspaceId(ws.getId()), ws.getCreatedAt(),
                ws.getPublicSlug(), ws.isStatusPageEnabled());
    }

    @Transactional
    public WorkspaceMemberDto updateMemberRole(UUID actorId, UUID workspaceId, UUID targetUserId, WorkspaceRole nextRole) {
        accessService.resolveWorkspace(actorId, workspaceId, WorkspaceRole.OWNER);
        if (actorId.equals(targetUserId) && nextRole != WorkspaceRole.OWNER) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Owners cannot demote themselves");
        }
        WorkspaceMemberEntity target = memberRepository.findByWorkspaceIdAndUserId(workspaceId, targetUserId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Member not found"));
        target.setRole(nextRole);
        memberRepository.save(target);
        UserEntity user = userRepository.findById(targetUserId).orElse(null);
        activityService.record(workspaceId, actorId, ActionType.MEMBER_ROLE_UPDATED,
                "Updated " + (user != null ? user.getDisplayName() : "member") + " role to " + nextRole.name());
        return new WorkspaceMemberDto(targetUserId, user != null ? user.getEmail() : "",
                user != null ? user.getDisplayName() : "Member", nextRole, target.getJoinedAt());
    }

    @Transactional
    public void removeMember(UUID actorId, UUID workspaceId, UUID targetUserId) {
        accessService.resolveWorkspace(actorId, workspaceId, WorkspaceRole.OWNER);
        if (actorId.equals(targetUserId)) {
            throw new PulseGuardException(ErrorCode.VALIDATION_FAILED, "Owner cannot remove themselves");
        }
        WorkspaceMemberEntity target = memberRepository.findByWorkspaceIdAndUserId(workspaceId, targetUserId)
                .orElseThrow(() -> new PulseGuardException(ErrorCode.NOT_FOUND, "Member not found"));
        memberRepository.delete(target);
        activityService.record(workspaceId, actorId, ActionType.MEMBER_REMOVED, "Removed a team member");
    }

    @Transactional(readOnly = true)
    public List<MonitorGroupDto> listMonitorGroups(UUID userId, UUID workspaceId) {
        var access = accessService.resolveWorkspace(userId, workspaceId, WorkspaceRole.VIEWER);
        List<MonitorGroupEntity> groups = groupRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(access.workspaceId());
        List<MonitorEntity> monitors = monitorRepository.findAllByWorkspaceIdOrderByCreatedAtDesc(access.workspaceId());
        Map<UUID, List<MonitorEntity>> byGroup = monitors.stream()
                .filter(m -> m.getGroupId() != null)
                .collect(Collectors.groupingBy(MonitorEntity::getGroupId));
        return groups.stream().map(g -> {
            List<MonitorEntity> children = byGroup.getOrDefault(g.getId(), List.of());
            int up = (int) children.stream().filter(m -> m.getHealthState() == HealthState.UP || m.getHealthState() == HealthState.RECOVERED).count();
            int deg = (int) children.stream().filter(m -> m.getHealthState() == HealthState.DEGRADED).count();
            int down = (int) children.stream().filter(m -> m.getHealthState() == HealthState.CONFIRMED_DOWN).count();
            int pend = children.size() - up - deg - down;
            return new MonitorGroupDto(g.getId(), g.getName(), g.getStackType(), children.size(), up, deg, down, pend, g.getCreatedAt());
        }).toList();
    }

    private static String sha256Hex(String value) {
        try {
            byte[] hashed = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}