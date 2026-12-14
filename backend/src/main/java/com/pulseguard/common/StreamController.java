package com.pulseguard.common;

import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceMemberEntity.WorkspaceRole;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/stream")
public class StreamController {

    private final WorkspaceAccessService workspaceAccessService;
    private final RealtimeEventBus realtimeEventBus;

    public StreamController(WorkspaceAccessService workspaceAccessService, RealtimeEventBus realtimeEventBus) {
        this.workspaceAccessService = workspaceAccessService;
        this.realtimeEventBus = realtimeEventBus;
    }

    @GetMapping(value = "/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader) {
        UUID userId = SecurityActor.currentUserId(jwt);
        UUID wsId = workspaceAccessService.resolveWorkspace(
                userId, WorkspaceAccessService.parseWorkspaceHeader(wsHeader), WorkspaceRole.VIEWER).workspaceId();
        return realtimeEventBus.subscribe(wsId);
    }
}
