package com.pulseguard.ai;

import com.pulseguard.ai.AiAssistantService.AssistantRequest;
import com.pulseguard.ai.AiAssistantService.AssistantResponse;
import com.pulseguard.ai.UserApiKeyService.ApiKeyStatusDto;
import com.pulseguard.common.SecurityActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class AiAssistantController {

    public record SaveApiKeyRequest(@NotBlank @Size(min = 16, max = 256) String apiKey) {
    }

    private final UserApiKeyService userApiKeyService;
    private final AiAssistantService aiAssistantService;

    public AiAssistantController(
            UserApiKeyService userApiKeyService,
            AiAssistantService aiAssistantService) {
        this.userApiKeyService = userApiKeyService;
        this.aiAssistantService = aiAssistantService;
    }

    @GetMapping("/settings/ai-key")
    public ApiKeyStatusDto getAiKeyStatus(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return userApiKeyService.getStatus(userId);
    }

    @PutMapping("/settings/ai-key")
    public ApiKeyStatusDto saveAiKey(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SaveApiKeyRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return userApiKeyService.saveKey(userId, request.apiKey());
    }

    @DeleteMapping("/settings/ai-key")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAiKey(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = SecurityActor.currentUserId(jwt);
        userApiKeyService.deleteKey(userId);
    }

    @PostMapping("/ai/assistant")
    public AssistantResponse askAssistant(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AssistantRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return aiAssistantService.ask(userId, request);
    }
}
