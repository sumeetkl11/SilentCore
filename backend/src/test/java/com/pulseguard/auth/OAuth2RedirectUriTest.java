package com.pulseguard.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "pulseguard.oauth2.enabled=true",
        "pulseguard.app.base-url=https://silentcore-ops.vercel.app",
        "spring.security.oauth2.client.registration.google.client-id=test-google-id",
        "spring.security.oauth2.client.registration.google.client-secret=test-google-secret",
        "spring.security.oauth2.client.registration.github.client-id=test-github-id",
        "spring.security.oauth2.client.registration.github.client-secret=test-github-secret"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OAuth2RedirectUriTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void enabledOAuth2UsesAppBaseUrlCallbackUri() throws Exception {
        mockMvc.perform(get("/api/v1/auth/oauth2/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.google").value(true))
                .andExpect(jsonPath("$.github").value(true));

        MvcResult googleRedirect = mockMvc.perform(get("/api/v1/auth/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertThat(URLDecoder.decode(googleRedirect.getResponse().getRedirectedUrl(), StandardCharsets.UTF_8))
                .contains("redirect_uri=https://silentcore-ops.vercel.app/api/v1/auth/oauth2/callback/google");

        MvcResult githubRedirect = mockMvc.perform(get("/api/v1/auth/oauth2/authorization/github"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        assertThat(URLDecoder.decode(githubRedirect.getResponse().getRedirectedUrl(), StandardCharsets.UTF_8))
                .contains("redirect_uri=https://silentcore-ops.vercel.app/api/v1/auth/oauth2/callback/github");
    }
}
