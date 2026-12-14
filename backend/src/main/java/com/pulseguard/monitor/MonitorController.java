package com.pulseguard.monitor;

import com.pulseguard.common.SecurityActor;
import com.pulseguard.monitor.MonitorDtos.BatchCreateMonitorsRequest;
import com.pulseguard.monitor.MonitorDtos.BatchCreateMonitorsResponse;
import com.pulseguard.monitor.MonitorDtos.CreateMonitorRequest;
import com.pulseguard.monitor.MonitorDtos.MonitorDetailDto;
import com.pulseguard.monitor.MonitorDtos.MonitorSummaryDto;
import com.pulseguard.monitor.MonitorDtos.UpdateMonitorRequest;
import com.pulseguard.monitor.MonitorEntity.HealthState;
import com.pulseguard.monitor.MonitorEntity.PresetMode;
import com.pulseguard.workspace.WorkspaceAccessService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/monitors")
public class MonitorController {

    private final MonitorService monitorService;
    private final MonitorBatchService monitorBatchService;

    public MonitorController(MonitorService monitorService, MonitorBatchService monitorBatchService) {
        this.monitorService = monitorService;
        this.monitorBatchService = monitorBatchService;
    }

    @GetMapping
    public List<MonitorSummaryDto> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @RequestParam(required = false) HealthState state,
            @RequestParam(required = false) PresetMode presetMode) {
        return monitorService.listInWorkspace(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(wsHeader),
                state,
                presetMode);
    }

    @PostMapping
    public ResponseEntity<MonitorDetailDto> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @Valid @RequestBody CreateMonitorRequest request) {
        MonitorDetailDto created = monitorService.createInWorkspace(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(wsHeader),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/batch")
    public ResponseEntity<BatchCreateMonitorsResponse> createBatch(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @Valid @RequestBody BatchCreateMonitorsRequest request) {
        BatchCreateMonitorsResponse response = monitorBatchService.createBatch(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(wsHeader),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{id}")
    public MonitorDetailDto get(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id) {
        return monitorService.getInWorkspace(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(wsHeader),
                id);
    }

    @PutMapping("/{id}")
    public MonitorDetailDto update(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateMonitorRequest request) {
        return monitorService.updateInWorkspace(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(wsHeader),
                id,
                request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = WorkspaceAccessService.HEADER_WORKSPACE_ID, required = false) String wsHeader,
            @PathVariable UUID id) {
        monitorService.deleteInWorkspace(
                SecurityActor.currentUserId(jwt),
                WorkspaceAccessService.parseWorkspaceHeader(wsHeader),
                id);
    }
}
