package com.pulseguard.incident;

import com.pulseguard.common.PulseGuardException;
import com.pulseguard.common.PulseGuardException.ErrorCode;
import com.pulseguard.incident.IncidentEntity.IncidentKind;
import com.pulseguard.incident.IncidentEntity.IncidentSeverity;
import com.pulseguard.incident.IncidentEntity.IncidentStatus;
import com.pulseguard.workspace.WorkspaceAccessService;
import com.pulseguard.workspace.WorkspaceActivityService;
import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({IncidentService.class, WorkspaceAccessService.class, WorkspaceActivityService.class})
@ActiveProfiles("test")
class IncidentServiceTest {

    @Autowired
    private IncidentService incidentService;

    @Autowired
    private IncidentRepository incidentRepository;

    @Autowired
    private EntityManager entityManager;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    void openOrUpdateActiveIncidentIsIdempotentPerMonitorAndKindWithJsonbRoundTrip() {
        UUID userId = UUID.randomUUID();
        UUID monitorId = UUID.randomUUID();
        JsonNode initialDiff = jsonMapper.readTree(
                "{\"diffFingerprint\":\"abc123\",\"changes\":[{\"path\":\"$.id\",\"severity\":\"WARNING\"}]}");
        JsonNode initialAst = jsonMapper.readTree("{\"nodeKind\":\"OBJECT\",\"children\":{\"id\":{\"nodeKind\":\"PRIMITIVE\"}}}");

        IncidentEntity opened = incidentService.openOrUpdateActiveIncident(
                monitorId, userId, IncidentKind.SCHEMA_DRIFT, IncidentSeverity.WARNING,
                "Field $.id nullable flip", initialDiff, initialAst);
        flushAndClear();

        IncidentEntity reloaded = incidentRepository.findById(opened.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(IncidentStatus.OPEN);
        assertThat(reloaded.getSeverity()).isEqualTo(IncidentSeverity.WARNING);
        assertThat(reloaded.getOpenedAt()).isNotNull();
        assertThat(reloaded.getResolvedAt()).isNull();
        assertThat(reloaded.getStructuralDiff().get("diffFingerprint").asString()).isEqualTo("abc123");
        assertThat(reloaded.getCandidateSchemaAst().get("nodeKind").asString()).isEqualTo("OBJECT");

        JsonNode escalatedDiff = jsonMapper.readTree(
                "{\"diffFingerprint\":\"def456\",\"changes\":[{\"path\":\"$.id\",\"severity\":\"BREAKING\"}]}");
        IncidentEntity updated = incidentService.openOrUpdateActiveIncident(
                monitorId, userId, IncidentKind.SCHEMA_DRIFT, IncidentSeverity.BREAKING,
                "Required field $.id removed", escalatedDiff, initialAst);
        flushAndClear();

        assertThat(updated.getId()).isEqualTo(opened.getId());
        assertThat(incidentRepository.findAll()).hasSize(1);
        IncidentEntity afterUpdate = incidentRepository.findById(opened.getId()).orElseThrow();
        assertThat(afterUpdate.getSeverity()).isEqualTo(IncidentSeverity.BREAKING);
        assertThat(afterUpdate.getSummary()).isEqualTo("Required field $.id removed");
        assertThat(afterUpdate.getStructuralDiff().get("diffFingerprint").asString()).isEqualTo("def456");

        IncidentEntity downtime = incidentService.openOrUpdateActiveIncident(
                monitorId, userId, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL,
                "3 consecutive HTTP 500 responses");
        flushAndClear();

        assertThat(downtime.getId()).isNotEqualTo(opened.getId());
        assertThat(downtime.getStructuralDiff()).isNull();
        assertThat(incidentRepository.findAll()).hasSize(2);
    }

    @Test
    void acknowledgedIncidentUpdatesInPlaceAndResolvedAllowsFreshIncident() {
        UUID userId = UUID.randomUUID();
        UUID monitorId = UUID.randomUUID();
        IncidentEntity first = incidentService.openOrUpdateActiveIncident(
                monitorId, userId, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "Origin timeout across 3 probes");
        first.acknowledge();
        incidentRepository.save(first);
        flushAndClear();

        IncidentEntity updatedAck = incidentService.openOrUpdateActiveIncident(
                monitorId, userId, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "Origin timeout persisted");
        flushAndClear();

        assertThat(updatedAck.getId()).isEqualTo(first.getId());
        assertThat(updatedAck.getStatus()).isEqualTo(IncidentStatus.ACKNOWLEDGED);
        assertThat(incidentRepository.findAll()).hasSize(1);

        List<IncidentEntity> resolved = incidentService.resolveOpenIncidentsForMonitor(
                monitorId, IncidentKind.DOWNTIME, "Upstream pool restarted");
        flushAndClear();

        assertThat(resolved).hasSize(1);
        IncidentEntity persistedResolved = incidentRepository.findById(first.getId()).orElseThrow();
        assertThat(persistedResolved.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(persistedResolved.getResolvedAt()).isNotNull();
        assertThat(persistedResolved.getResolutionNote()).isEqualTo("Upstream pool restarted");

        IncidentEntity second = incidentService.openOrUpdateActiveIncident(
                monitorId, userId, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "Fresh outage after recovery");
        assertThat(second.getId()).isNotEqualTo(first.getId());
        assertThat(second.getStatus()).isEqualTo(IncidentStatus.OPEN);
        assertThat(incidentRepository.findAll()).hasSize(2);
    }

    @Test
    void resolveOpenIncidentsForMonitorTouchesOnlyMatchingKindAndPersistsAiExplanation() {
        UUID userId = UUID.randomUUID();
        UUID monitorId = UUID.randomUUID();
        IncidentEntity ssl = incidentService.openOrUpdateActiveIncident(
                monitorId, userId, IncidentKind.SSL_EXPIRY, IncidentSeverity.WARNING, "TLS cert expires in 10 days");
        IncidentEntity downtime = incidentService.openOrUpdateActiveIncident(
                monitorId, userId, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "Connection refused on port 443");
        ssl.attachAiExplanation(jsonMapper.readTree("{\"summary\":\"Cert expires soon\"}"));
        incidentRepository.save(ssl);
        flushAndClear();

        List<IncidentEntity> resolved = incidentService.resolveOpenIncidentsForMonitor(
                monitorId, IncidentKind.SSL_EXPIRY, "Renewed cert");
        flushAndClear();

        assertThat(resolved).extracting(IncidentEntity::getId).containsExactly(ssl.getId());
        IncidentEntity reloadedSsl = incidentRepository.findById(ssl.getId()).orElseThrow();
        assertThat(reloadedSsl.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(reloadedSsl.getAiExplanation().get("summary").asString()).isEqualTo("Cert expires soon");
        assertThat(incidentRepository.findById(downtime.getId()).orElseThrow().getStatus()).isEqualTo(IncidentStatus.OPEN);
        assertThat(incidentService.resolveOpenIncidentsForMonitor(monitorId, IncidentKind.SSL_EXPIRY, "No-op")).isEmpty();
    }

    @Test
    void listForUserFiltersByStatusAndKindSortedNewestFirst() {
        UUID user1 = UUID.randomUUID();
        UUID user2 = UUID.randomUUID();
        UUID m1 = UUID.randomUUID();
        Instant t0 = Instant.parse("2026-12-12T10:00:00Z");

        IncidentEntity olderResolved = incidentRepository.save(new IncidentEntity(
                m1, user1, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "Older resolved outage",
                null, null, IncidentStatus.RESOLVED, "Fixed", t0, t0.plusSeconds(60)));
        IncidentEntity middleOpen = incidentRepository.save(new IncidentEntity(
                m1, user1, IncidentKind.SCHEMA_DRIFT, IncidentSeverity.BREAKING, "Middle open drift",
                null, null, IncidentStatus.OPEN, null, t0.plusSeconds(120), null));
        IncidentEntity newestOpen = incidentRepository.save(new IncidentEntity(
                UUID.randomUUID(), user1, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "Newest open outage",
                null, null, IncidentStatus.OPEN, null, t0.plusSeconds(240), null));
        incidentRepository.save(new IncidentEntity(
                UUID.randomUUID(), user2, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "Other tenant outage",
                null, null, IncidentStatus.OPEN, null, t0.plusSeconds(300), null));
        flushAndClear();

        assertThat(incidentService.listForUser(user1, null, null))
                .extracting(IncidentEntity::getId).containsExactly(newestOpen.getId(), middleOpen.getId(), olderResolved.getId());
        assertThat(incidentService.listForUser(user1, IncidentStatus.OPEN, null))
                .extracting(IncidentEntity::getId).containsExactly(newestOpen.getId(), middleOpen.getId());
        assertThat(incidentService.listForUser(user1, null, IncidentKind.DOWNTIME))
                .extracting(IncidentEntity::getId).containsExactly(newestOpen.getId(), olderResolved.getId());
        assertThat(incidentService.listForUser(user1, IncidentStatus.OPEN, IncidentKind.SCHEMA_DRIFT))
                .extracting(IncidentEntity::getId).containsExactly(middleOpen.getId());
    }

    @Test
    void ownedLookupAndResolutionEnforceTenantIsolationAndFieldBounds() {
        UUID owner = UUID.randomUUID();
        UUID intruder = UUID.randomUUID();
        UUID monitorId = UUID.randomUUID();
        IncidentEntity owned = incidentService.openOrUpdateActiveIncident(
                monitorId, owner, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "12345");
        flushAndClear();

        assertThat(incidentService.getOwnedIncident(owner, owned.getId()).getId()).isEqualTo(owned.getId());
        assertPulseError(ErrorCode.NOT_FOUND, () -> incidentService.getOwnedIncident(intruder, owned.getId()));
        assertPulseError(ErrorCode.NOT_FOUND, () -> incidentService.getOwnedIncident(owner, UUID.randomUUID()));
        assertPulseError(ErrorCode.NOT_FOUND, () -> incidentService.resolveOwnedIncident(intruder, owned.getId(), "Nope"));

        IncidentEntity resolved = incidentService.resolveOwnedIncident(owner, owned.getId(), "   ");
        flushAndClear();
        assertThat(resolved.getStatus()).isEqualTo(IncidentStatus.RESOLVED);
        assertThat(resolved.getResolutionNote()).isNull();
        Instant firstResolvedAt = resolved.getResolvedAt();

        IncidentEntity resolvedAgain = incidentService.resolveOwnedIncident(owner, owned.getId(), "n".repeat(2000));
        assertThat(resolvedAgain.getResolvedAt()).isEqualTo(firstResolvedAt);
        assertThat(resolvedAgain.getResolutionNote()).hasSize(2000);

        assertThat(incidentService.openOrUpdateActiveIncident(
                monitorId, owner, IncidentKind.SSL_EXPIRY, IncidentSeverity.INFO, "x".repeat(280)).getSummary())
                .hasSize(280);
        assertPulseError(ErrorCode.VALIDATION_FAILED, () -> incidentService.openOrUpdateActiveIncident(
                monitorId, owner, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "bad"));
        assertPulseError(ErrorCode.VALIDATION_FAILED, () -> incidentService.openOrUpdateActiveIncident(
                monitorId, owner, IncidentKind.DOWNTIME, IncidentSeverity.CRITICAL, "x".repeat(281)));
        assertPulseError(ErrorCode.VALIDATION_FAILED, () -> incidentService.resolveOwnedIncident(
                owner, owned.getId(), "n".repeat(2001)));
    }

    private static void assertPulseError(ErrorCode expected, ThrowingCallable action) {
        assertThatThrownBy(action)
                .isInstanceOf(PulseGuardException.class)
                .extracting(ex -> ((PulseGuardException) ex).getErrorCode())
                .isEqualTo(expected);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
