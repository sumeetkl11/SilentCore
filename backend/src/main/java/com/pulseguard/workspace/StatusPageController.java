package com.pulseguard.workspace;

import com.pulseguard.common.SecurityActor;
import com.pulseguard.workspace.StatusPageService.PublicStatusPageDto;
import com.pulseguard.workspace.StatusPageService.UpdateStatusPageRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

@RestController
public class StatusPageController {

    private final StatusPageService statusPageService;

    public StatusPageController(StatusPageService statusPageService) {
        this.statusPageService = statusPageService;
    }

    @PutMapping("/api/v1/workspaces/{id}/status-page")
    public UpdateStatusPageRequest updateStatusPage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestBody UpdateStatusPageRequest request) {
        return statusPageService.updateSettings(SecurityActor.currentUserId(jwt), id, request);
    }

    @GetMapping("/api/v1/public/status/{slug}")
    public PublicStatusPageDto getPublicStatus(@PathVariable String slug) {
        return statusPageService.getPublicStatus(slug);
    }

    @GetMapping(value = "/api/v1/public/status/{slug}/badge.svg", produces = "image/svg+xml")
    public ResponseEntity<String> getPublicBadge(@PathVariable String slug) {
        PublicStatusPageDto page = statusPageService.getPublicStatus(slug);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS))
                .body(statusPageService.renderUptimeBadgeSvg(page));
    }
}
