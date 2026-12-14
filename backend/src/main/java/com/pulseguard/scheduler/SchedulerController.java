package com.pulseguard.scheduler;

import com.pulseguard.common.SecurityActor;
import com.pulseguard.scheduler.SchedulerControlService.SchedulerStatusResponse;
import com.pulseguard.scheduler.SchedulerControlService.SchedulerUpdateResponse;
import com.pulseguard.workspace.WorkspaceAccessService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/scheduler/status")
public class SchedulerController {

    public record UpdateSchedulerStatusRequest(
            @NotNull(message = "schedulerEnabled is required") Boolean schedulerEnabled) {
    }

    private final SchedulerControlService schedulerControlService;

    public SchedulerController(SchedulerControlService schedulerControlService) {
        this.schedulerControlService = schedulerControlService;
    }

    @GetMapping
    public SchedulerStatusResponse getStatus(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader) {
        return schedulerControlService.getStatus(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(wsHeader));
    }

    @PutMapping
    public SchedulerUpdateResponse updateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @Valid @RequestBody UpdateSchedulerStatusRequest request) {
        return schedulerControlService.updateStatus(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(wsHeader),
                request.schedulerEnabled());
    }
}
