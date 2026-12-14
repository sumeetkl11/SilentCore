package com.pulseguard.workspace;

import com.pulseguard.common.SecurityActor;
import com.pulseguard.workspace.DeployCanaryService.CanaryRequest;
import com.pulseguard.workspace.DeployCanaryService.CanaryResponse;
import com.pulseguard.workspace.DeployCanaryService.CreateDeployKeyRequest;
import com.pulseguard.workspace.DeployCanaryService.CreatedDeployKeyDto;
import com.pulseguard.workspace.DeployCanaryService.DeployKeySummaryDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class DeployCanaryController {

    private final DeployCanaryService canaryService;

    public DeployCanaryController(DeployCanaryService canaryService) {
        this.canaryService = canaryService;
    }

    @GetMapping("/api/v1/workspaces/{id}/deploy-keys")
    public List<DeployKeySummaryDto> listKeys(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return canaryService.listKeys(SecurityActor.currentUserId(jwt), id);
    }

    @PostMapping("/api/v1/workspaces/{id}/deploy-keys")
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedDeployKeyDto createKey(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody(required = false) CreateDeployKeyRequest req) {
        return canaryService.createKey(SecurityActor.currentUserId(jwt), id, req == null ? null : req.label());
    }

    @DeleteMapping("/api/v1/workspaces/{id}/deploy-keys/{keyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeKey(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID keyId) {
        canaryService.revokeKey(SecurityActor.currentUserId(jwt), id, keyId);
    }

    @PostMapping("/api/v1/deploy/canary")
    public ResponseEntity<CanaryResponse> runCanary(
            @RequestHeader(value = "X-Deploy-Key", required = false) String deployKey,
            @RequestBody(required = false) CanaryRequest request) {
        CanaryResponse res = canaryService.runCanary(deployKey, request);
        return ResponseEntity.status(res.passed() ? HttpStatus.OK : HttpStatus.UNPROCESSABLE_CONTENT).body(res);
    }
}
