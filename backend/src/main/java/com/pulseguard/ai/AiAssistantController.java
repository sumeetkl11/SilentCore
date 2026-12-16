package com.pulseguard.ai;

import com.pulseguard.ai.AiAssistantService.AssistantRequest;
import com.pulseguard.ai.AiAssistantService.AssistantResponse;
import com.pulseguard.ai.LlmModelCatalogService.ModelCatalogResponse;
import com.pulseguard.ai.UserApiKeyService.ApiKeyStatusDto;
import com.pulseguard.ai.UserApiKeyService.DecryptedByokConfig;
import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.common.SecurityActor;
import jakarta.validation.Valid;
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

    public record SaveApiKeyRequest(
            @Size(max = 256) String apiKey,
            @Size(max = 32) String provider,
            @Size(max = 120) String model) {
    }

    public record DiscoverModelsRequest(
            @Size(max = 256) String apiKey,
            @Size(max = 32) String provider) {
    }

    private final UserApiKeyService userApiKeyService;
    private final AiAssistantService aiAssistantService;
    private final LlmModelCatalogService modelCatalogService;

    public AiAssistantController(
            UserApiKeyService userApiKeyService,
            AiAssistantService aiAssistantService,
            LlmModelCatalogService modelCatalogService) {
        this.userApiKeyService = userApiKeyService;
        this.aiAssistantService = aiAssistantService;
        this.modelCatalogService = modelCatalogService;
    }

    @GetMapping("/settings/ai-key")
    public ApiKeyStatusDto getAiKeyStatus(@AuthenticationPrincipal Jwt jwt) {
        return userApiKeyService.getStatus(SecurityActor.currentUserId(jwt));
    }

    @PutMapping("/settings/ai-key")
    public ApiKeyStatusDto saveAiKey(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SaveApiKeyRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return userApiKeyService.saveKey(userId, request.apiKey(), request.provider(), request.model());
    }

    @PostMapping("/settings/ai-key/models")
    public ModelCatalogResponse discoverModels(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody(required = false) DiscoverModelsRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        String key = (request != null && request.apiKey() != null && !request.apiKey().isBlank())
                ? request.apiKey().trim()
                : userApiKeyService.resolveDecryptedConfig(userId)
                        .map(DecryptedByokConfig::apiKey)
                        .orElseThrow(() -> new PulseGuardException(
                                ErrorCode.VALIDATION_FAILED, "Enter an API key first to load available models"));
        String provider = request != null ? request.provider() : null;
        return modelCatalogService.discoverModels(key, provider);
    }

    @DeleteMapping("/settings/ai-key")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAiKey(@AuthenticationPrincipal Jwt jwt) {
        userApiKeyService.deleteKey(SecurityActor.currentUserId(jwt));
    }

    @PostMapping("/ai/assistant")
    public AssistantResponse askAssistant(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AssistantRequest request) {
        UUID userId = SecurityActor.currentUserId(jwt);
        return aiAssistantService.ask(userId, request);
    }
}
