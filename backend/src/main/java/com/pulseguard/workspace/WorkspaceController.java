package com.pulseguard.workspace;

import com.pulseguard.common.SecurityActor;
import com.pulseguard.workspace.WorkspaceDtos.AcceptInviteRequest;
import com.pulseguard.workspace.WorkspaceDtos.ActivityLogDto;
import com.pulseguard.workspace.WorkspaceDtos.CreateWorkspaceRequest;
import com.pulseguard.workspace.WorkspaceDtos.InviteDto;
import com.pulseguard.workspace.WorkspaceDtos.InviteRequest;
import com.pulseguard.workspace.WorkspaceDtos.MonitorGroupDto;
import com.pulseguard.workspace.WorkspaceDtos.UpdateMemberRoleRequest;
import com.pulseguard.workspace.WorkspaceDtos.WorkspaceDto;
import com.pulseguard.workspace.WorkspaceDtos.WorkspaceMemberDto;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class WorkspaceController {

    private final WorkspaceService workspaceService;
    private final WorkspaceAccessService accessService;
    private final WorkspaceActivityService activityService;

    public WorkspaceController(
            WorkspaceService workspaceService,
            WorkspaceAccessService accessService,
            WorkspaceActivityService activityService) {
        this.workspaceService = workspaceService;
        this.accessService = accessService;
        this.activityService = activityService;
    }

    @GetMapping("/workspaces")
    public List<WorkspaceDto> list(@AuthenticationPrincipal Jwt jwt) {
        return workspaceService.listWorkspaces(SecurityActor.currentUserId(jwt));
    }

    @PostMapping("/workspaces")
    public ResponseEntity<WorkspaceDto> create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateWorkspaceRequest request) {
        WorkspaceDto created = workspaceService.createWorkspace(SecurityActor.currentUserId(jwt), request.name());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/workspaces/{id}/members")
    public List<WorkspaceMemberDto> members(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return workspaceService.listMembers(SecurityActor.currentUserId(jwt), id);
    }

    @PostMapping("/workspaces/{id}/invites")
    public ResponseEntity<InviteDto> invite(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @Valid @RequestBody InviteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(workspaceService.createInvite(SecurityActor.currentUserId(jwt), id, request));
    }

    @PostMapping("/workspaces/invites/accept")
    public WorkspaceDto acceptInvite(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AcceptInviteRequest request) {
        return workspaceService.acceptInvite(SecurityActor.currentUserId(jwt), request.token());
    }

    @PutMapping("/workspaces/{id}/members/{memberUserId}")
    public WorkspaceMemberDto updateRole(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID memberUserId,
            @Valid @RequestBody UpdateMemberRoleRequest request) {
        return workspaceService.updateMemberRole(
                SecurityActor.currentUserId(jwt), id, memberUserId, request.role());
    }

    @DeleteMapping("/workspaces/{id}/members/{memberUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @PathVariable UUID memberUserId) {
        workspaceService.removeMember(SecurityActor.currentUserId(jwt), id, memberUserId);
    }

    @GetMapping("/workspaces/{id}/activity")
    public List<ActivityLogDto> activity(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        accessService.resolveWorkspace(SecurityActor.currentUserId(jwt), id, WorkspaceRole.VIEWER);
        return activityService.listRecent(id);
    }

    @GetMapping("/monitor-groups")
    public List<MonitorGroupDto> monitorGroups(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String workspaceHeader) {
        return workspaceService.listMonitorGroups(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(workspaceHeader));
    }
}
