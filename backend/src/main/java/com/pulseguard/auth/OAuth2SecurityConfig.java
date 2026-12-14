package com.pulseguard.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

@Configuration
@ConditionalOnProperty(prefix = "pulseguard.oauth2", name = "enabled", havingValue = "true")
public class OAuth2SecurityConfig {

    @FunctionalInterface
    public interface OAuth2LoginCustomizer {
        void customize(HttpSecurity http) throws Exception;
    }

    @Bean
    public OAuth2LoginCustomizer oauth2LoginCustomizer(
            OAuth2SuccessHandler successHandler,
            @Value("${pulseguard.app.base-url:http://localhost:5173}") String appBaseUrl) {
        String cleanBase = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
        return http -> http.oauth2Login(oauth2 -> oauth2
                .authorizationEndpoint(a -> a.baseUri("/api/v1/auth/oauth2/authorization"))
                .redirectionEndpoint(r -> r.baseUri("/api/v1/auth/oauth2/callback/*"))
                .successHandler(successHandler)
                .failureHandler((req, res, ex) -> res.sendRedirect(cleanBase + "/login?oauthError=oauth_failed")));
    }
}
