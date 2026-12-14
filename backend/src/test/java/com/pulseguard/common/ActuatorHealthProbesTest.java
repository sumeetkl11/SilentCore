package com.pulseguard.common;

import com.pulseguard.auth.AuthDtos.RegisterRequest;
import com.pulseguard.auth.AuthService;
import com.pulseguard.auth.RefreshSessionRepository;
import com.pulseguard.auth.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.LivenessState;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.flyway.autoconfigure.FlywayProperties;
import org.springframework.boot.health.actuate.endpoint.HealthEndpointGroup;
import org.springframework.boot.health.actuate.endpoint.HealthEndpointGroups;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.connection.ReactiveRedisConnection;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.connection.ReactiveServerCommands;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "management.health.redis.enabled=true",
        "management.endpoint.health.validate-group-membership=true"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ActuatorHealthProbesTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ApplicationEventPublisher eventPublisher;
    @Autowired private HealthEndpointGroups healthEndpointGroups;
    @Autowired private AuthService authService;
    @Autowired private UserRepository userRepository;
    @Autowired private RefreshSessionRepository refreshSessionRepository;

    @MockitoBean(extraInterfaces = ReactiveRedisConnectionFactory.class)
    private RedisConnectionFactory redisConnectionFactory;

    @BeforeEach
    void setUp() {
        stubHealthyRedis();
        AvailabilityChangeEvent.publish(eventPublisher, this, LivenessState.CORRECT);
        AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.ACCEPTING_TRAFFIC);
        refreshSessionRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void readinessAndLivenessProbesArePublicAndHideDetailsWhenUnauthorized() throws Exception {
        for (String path : new String[]{"/actuator/health", "/actuator/health/readiness", "/actuator/health/liveness"}) {
            mockMvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.components").doesNotExist())
                    .andExpect(jsonPath("$.details").doesNotExist());
        }

        HealthEndpointGroup readiness = healthEndpointGroups.get("readiness");
        assertThat(readiness).isNotNull();
        assertThat(readiness.isMember("readinessState")).isTrue();
        assertThat(readiness.isMember("db")).isTrue();
        assertThat(readiness.isMember("redis")).isTrue();

        HealthEndpointGroup liveness = healthEndpointGroups.get("liveness");
        assertThat(liveness).isNotNull();
        assertThat(liveness.isMember("livenessState")).isTrue();
        assertThat(liveness.isMember("db")).isFalse();
        assertThat(liveness.isMember("redis")).isFalse();
    }

    @Test
    void authorizedRequestsReceiveReadinessDbAndRedisComponentDetails() throws Exception {
        String accessToken = authService.register(new RegisterRequest(
                "ops@pulseguard.dev", "StrongPassword123!", "Ops Engineer")).accessToken();

        mockMvc.perform(get("/actuator/health/readiness")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.readinessState.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.redis.status").value("UP"));

        mockMvc.perform(get("/actuator/health")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.components.db.status").value("UP"))
                .andExpect(jsonPath("$.components.redis.status").value("UP"));
    }

    @Test
    void redisFailureMarksReadiness503WithoutLeakingDetailsWhileLivenessStays200() throws Exception {
        String accessToken = authService.register(new RegisterRequest(
                "sre@pulseguard.dev", "StrongPassword123!", "SRE")).accessToken();

        doThrow(new RedisConnectionFailureException("Upstash TLS handshake failed"))
                .when((ReactiveRedisConnectionFactory) redisConnectionFactory).getReactiveConnection();

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.components").doesNotExist())
                .andExpect(jsonPath("$.details").doesNotExist());

        mockMvc.perform(get("/actuator/health/readiness")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.components.redis.status").value("DOWN"))
                .andExpect(jsonPath("$.components.db.status").value("UP"));

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void availabilityStateChangesReturn503WithoutLeakingDetails() throws Exception {
        try {
            AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.REFUSING_TRAFFIC);
            mockMvc.perform(get("/actuator/health/readiness"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.status").value("OUT_OF_SERVICE"))
                    .andExpect(jsonPath("$.components").doesNotExist());

            mockMvc.perform(get("/actuator/health/liveness"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"));
        } finally {
            AvailabilityChangeEvent.publish(eventPublisher, this, ReadinessState.ACCEPTING_TRAFFIC);
        }

        try {
            AvailabilityChangeEvent.publish(eventPublisher, this, LivenessState.BROKEN);
            mockMvc.perform(get("/actuator/health/liveness"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.status").value("DOWN"))
                    .andExpect(jsonPath("$.components").doesNotExist());
        } finally {
            AvailabilityChangeEvent.publish(eventPublisher, this, LivenessState.CORRECT);
        }
    }

    @Test
    void flywayDirectUrlRetriesAndProdGroupValidationResolveCleanlyFromApplicationYaml() throws IOException {
        List<PropertySource<?>> docs = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yaml"));
        assertThat(docs).hasSize(2);
        assertThat(docs.get(0).getProperty("spring.config.activate.on-profile")).isNull();
        assertThat(docs.get(1).getProperty("spring.config.activate.on-profile")).isEqualTo("test");
        assertThat(docs.get(1).getProperty("management.endpoint.health.validate-group-membership")).isEqualTo(false);

        String poolerUrl = "jdbc:postgresql://ep-demo-pooler.ap-southeast-1.aws.neon.tech/neondb?sslmode=require";
        String directUrl = "jdbc:postgresql://ep-demo.ap-southeast-1.aws.neon.tech/neondb?sslmode=require";

        StandardEnvironment prodEnv = loadProdDocument(docs.get(0), Map.of(
                "NEON_JDBC_URL", poolerUrl,
                "NEON_DIRECT_JDBC_URL", directUrl,
                "NEON_USERNAME", "neondb_owner",
                "NEON_PASSWORD", "test-secret"
        ));
        FlywayProperties splitFlyway = Binder.get(prodEnv).bind("spring.flyway", FlywayProperties.class).get();
        assertThat(prodEnv.getProperty("spring.datasource.url")).isEqualTo(poolerUrl);
        assertThat(splitFlyway.getUrl()).isEqualTo(directUrl).doesNotContain("-pooler");
        assertThat(splitFlyway.getUser()).isEqualTo("neondb_owner");
        assertThat(splitFlyway.getPassword()).isEqualTo("test-secret");
        assertThat(splitFlyway.getConnectRetries()).isEqualTo(6);
        assertThat(splitFlyway.getConnectRetriesInterval()).isEqualTo(Duration.ofSeconds(20));
        assertThat(prodEnv.getProperty("management.endpoint.health.probes.enabled")).isEqualTo("true");
        assertThat(prodEnv.getProperty("management.endpoint.health.show-details")).isEqualTo("when_authorized");
        assertThat(prodEnv.getProperty("management.endpoint.health.validate-group-membership")).isNull();

        StandardEnvironment fallbackEnv = loadProdDocument(docs.get(0), Map.of("NEON_JDBC_URL", directUrl));
        assertThat(Binder.get(fallbackEnv).bind("spring.flyway", FlywayProperties.class).get().getUrl())
                .isEqualTo(directUrl);

        StandardEnvironment defaultEnv = loadProdDocument(docs.get(0), Map.of());
        FlywayProperties defaultFlyway = Binder.get(defaultEnv).bind("spring.flyway", FlywayProperties.class).get();
        assertThat(defaultFlyway.getUrl()).isEqualTo("jdbc:postgresql://localhost:5432/pulseguard");
        assertThat(defaultFlyway.getUser()).isEqualTo("pulseguard");
        assertThat(defaultFlyway.getPassword()).isEqualTo("pulseguard");
    }

    private void stubHealthyRedis() {
        ReactiveRedisConnection connection = mock(ReactiveRedisConnection.class);
        ReactiveServerCommands serverCommands = mock(ReactiveServerCommands.class);
        Properties info = new Properties();
        info.setProperty("redis_version", "7.2.0");
        when(serverCommands.info("server")).thenReturn(Mono.just(info));
        when(connection.serverCommands()).thenReturn(serverCommands);
        when(connection.closeLater()).thenReturn(Mono.empty());
        doReturn(connection).when((ReactiveRedisConnectionFactory) redisConnectionFactory).getReactiveConnection();
    }

    private StandardEnvironment loadProdDocument(PropertySource<?> prodDoc, Map<String, Object> envOverrides) {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        env.getPropertySources().addFirst(new MapPropertySource("test-env", envOverrides));
        env.getPropertySources().addLast(prodDoc);
        return env;
    }
}
