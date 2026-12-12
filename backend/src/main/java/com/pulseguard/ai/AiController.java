package com.pulseguard.ai;

import com.pulseguard.ai.AiDtos.AiExplanationDto;
import com.pulseguard.ai.AiDtos.AiUsageSummaryDto;
import com.pulseguard.common.SecurityActor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class AiController {

    private final DriftExplainerService driftExplainerService;

    public AiController(DriftExplainerService driftExplainerService) {
        this.driftExplainerService = driftExplainerService;
    }

    @PostMapping("/incidents/{id}/explain")
    public AiExplanationDto explainIncident(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return driftExplainerService.explainDrift(userId, id);
    }

    @GetMapping("/ai/usage")
    public AiUsageSummaryDto getAiUsage(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "30") int days) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return driftExplainerService.getUsageSummary(userId, days);
    }
}
