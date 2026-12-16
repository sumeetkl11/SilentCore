package com.pulseguard.auth;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

import java.util.ArrayList;
import java.util.List;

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
        String cleanBase = stripTrailingSlash(appBaseUrl);
        return http -> http.oauth2Login(oauth2 -> oauth2
                .authorizationEndpoint(a -> a.baseUri("/api/v1/auth/oauth2/authorization"))
                .redirectionEndpoint(r -> r.baseUri("/api/v1/auth/oauth2/callback/*"))
                .successHandler(successHandler)
                .failureHandler((req, res, ex) -> res.sendRedirect(cleanBase + "/login?oauthError=oauth_failed")));
    }

    @Bean
    static BeanPostProcessor oauth2CallbackUriPostProcessor(Environment env) {
        String cleanBase = stripTrailingSlash(env.getProperty("pulseguard.app.base-url", "http://localhost:5173"));
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
                if (!(bean instanceof InMemoryClientRegistrationRepository repo)) {
                    return bean;
                }
                List<ClientRegistration> updated = new ArrayList<>();
                boolean changed = false;
                for (ClientRegistration reg : repo) {
                    if (reg.getRedirectUri() != null && reg.getRedirectUri().contains("/{action}/oauth2/code/")) {
                        updated.add(ClientRegistration.withClientRegistration(reg)
                                .redirectUri(cleanBase + "/api/v1/auth/oauth2/callback/{registrationId}")
                                .build());
                        changed = true;
                    } else {
                        updated.add(reg);
                    }
                }
                return changed ? new InMemoryClientRegistrationRepository(updated) : bean;
            }
        };
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
