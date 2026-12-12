package com.pulseguard.drift;

import com.pulseguard.drift.SchemaDriftClassifier.DriftClassification;
import com.pulseguard.drift.SchemaDriftClassifier.DriftSeverity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class SchemaDriftClassifierTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final SchemaInferer inferer = new SchemaInferer(jsonMapper);
    private final SchemaDriftClassifier classifier = new SchemaDriftClassifier(jsonMapper);

    @Autowired
    private SchemaBaselineRepository baselineRepository;

    @Test
    void classifiesIdenticalEmptyArraysNarrowingAndMapEntriesAsNone() {
        SchemaAstNode base = buildMergedBaseline(List.of(
                """
                {"id": 1, "price": 19.99, "items": [{"sku": "A"}], "emptyInitially": []}
                """,
                """
                {"id": 2, "price": 20.50, "items": [{"sku": "B"}], "emptyInitially": []}
                """));

        SchemaAstNode candEmptyArr = inferer.inferSample(jsonMapper.readTree("""
                {"id": 9, "price": 40, "items": [], "emptyInitially": [{"ok": true}]}
                """));
        DriftClassification result = classifier.classify(base, candEmptyArr);
        assertThat(result.severity()).isEqualTo(DriftSeverity.NONE);
        assertThat(result.changes()).isEmpty();
        assertThat(result.diffFingerprint()).matches("^[0-9a-f]{64}$");

        SchemaAstNode mapBase = inferer.inferSample(jsonMapper.readTree(buildDynamicMapJson(52, 100)));
        SchemaAstNode smallObjCand = inferer.inferSample(jsonMapper.readTree(buildDynamicMapJson(2, 999)));
        assertThat(classifier.classify(mapBase, smallObjCand).severity()).isEqualTo(DriftSeverity.NONE);
    }

    @Test
    void classifiesAddedFieldsAndOmittedOptionalFieldsAsInfoWithoutFalseBreaking() {
        SchemaAstNode base = buildMergedBaseline(List.of(
                """
                {"id": 1, "opt": "x", "nestedOpt": {"reqInner": "a"}}
                """,
                """
                {"id": 2}
                """));

        SchemaAstNode cand = inferer.inferSample(jsonMapper.readTree("""
                {"id": 3, "newBanner": "hello"}
                """));
        DriftClassification result = classifier.classify(base, cand);

        assertThat(result.severity()).isEqualTo(DriftSeverity.INFO);
        assertThat(result.changes()).extracting("changeType")
                .containsExactlyInAnyOrder("OPTIONAL_FIELD_OMITTED", "OPTIONAL_FIELD_OMITTED", "NEW_OPTIONAL_FIELD");
        assertThat(result.changes()).noneMatch(c -> c.severity() == DriftSeverity.BREAKING);
    }

    @Test
    void classifiesNullableFlipOnRequiredFieldAndIntegerWideningAsWarning() {
        SchemaAstNode base = inferer.inferSample(jsonMapper.readTree("""
                {"id": 1, "count": 10, "email": "a@b.com", "profile": {"tier": "pro"}}
                """));

        SchemaAstNode nullableFlip = inferer.inferSample(jsonMapper.readTree("""
                {"id": 1, "count": 10, "email": null, "profile": null}
                """));
        DriftClassification nullResult = classifier.classify(base, nullableFlip);
        assertThat(nullResult.severity()).isEqualTo(DriftSeverity.WARNING);
        assertThat(nullResult.changes()).extracting("path").containsExactlyInAnyOrder("$.email", "$.profile");

        SchemaAstNode widening = inferer.inferSample(jsonMapper.readTree("""
                {"id": 1, "count": 10.5, "email": "a@b.com", "profile": {"tier": "pro"}}
                """));
        DriftClassification wideResult = classifier.classify(base, widening);
        assertThat(wideResult.severity()).isEqualTo(DriftSeverity.WARNING);
        assertThat(wideResult.changes()).singleElement().satisfies(item -> {
            assertThat(item.path()).isEqualTo("$.count");
            assertThat(item.changeType()).isEqualTo("NUMERIC_WIDENING");
            assertThat(item.expectedType()).isEqualTo("INTEGER");
            assertThat(item.actualType()).isEqualTo("NUMBER");
        });
    }

    @Test
    void classifiesBreakingDriftAndNonJsonBody() {
        SchemaAstNode base = inferer.inferSample(jsonMapper.readTree("""
                {"data": {"tracking_id": "trk_1", "amount": 12.5, "tags": ["fast"]}}
                """));

        SchemaAstNode removed = inferer.inferSample(jsonMapper.readTree("""
                {"data": {"amount": 12.5, "tags": ["fast"]}}
                """));
        DriftClassification removedDrift = classifier.classify(base, removed);
        assertThat(removedDrift.severity()).isEqualTo(DriftSeverity.BREAKING);
        assertThat(removedDrift.changes()).singleElement().satisfies(item -> {
            assertThat(item.path()).isEqualTo("$.data.tracking_id");
            assertThat(item.changeType()).isEqualTo("REQUIRED_FIELD_REMOVED");
            assertThat(item.expectedType()).isEqualTo("STRING");
            assertThat(item.actualType()).isEqualTo("MISSING");
        });

        SchemaAstNode flipped = inferer.inferSample(jsonMapper.readTree("""
                {"data": {"tracking_id": "trk_1", "amount": "twelve", "tags": {"a": 1}}}
                """));
        DriftClassification flipDrift = classifier.classify(base, flipped);
        assertThat(flipDrift.severity()).isEqualTo(DriftSeverity.BREAKING);
        assertThat(flipDrift.changes()).extracting("changeType")
                .containsExactlyInAnyOrder("TYPE_CHANGED", "CONTAINER_CHANGED");

        DriftClassification nonJson = classifier.classify(base, null, true);
        assertThat(nonJson.severity()).isEqualTo(DriftSeverity.BREAKING);
        assertThat(nonJson.changes()).singleElement().satisfies(item -> {
            assertThat(item.path()).isEqualTo("$");
            assertThat(item.changeType()).isEqualTo("NON_JSON_RESPONSE");
            assertThat(item.actualType()).isEqualTo("NON_JSON");
        });
    }

    @Test
    void diffFingerprintIsDeterministicAndZeroPiiValuesAppearInDiffOutput() {
        SchemaAstNode base = inferer.inferSample(jsonMapper.readTree("""
                {"secretKey": "SECRET_VAL_ALPHA", "pin": 918273, "nested": {"req": "TOP_SECRET"}}
                """));
        SchemaAstNode cand1 = inferer.inferSample(jsonMapper.readTree("""
                {"nested": {}, "secretKey": "DIFFERENT_SECRET_1", "pin": "BAD_PIN_VALUE_1"}
                """));
        SchemaAstNode cand2 = inferer.inferSample(jsonMapper.readTree("""
                {"pin": "BAD_PIN_VALUE_2", "secretKey": "DIFFERENT_SECRET_2", "nested": {}}
                """));

        DriftClassification d1 = classifier.classify(base, cand1);
        DriftClassification d2 = classifier.classify(base, cand2);
        assertThat(d1.diffFingerprint()).matches("^[0-9a-f]{64}$").isEqualTo(d2.diffFingerprint());
        assertThat(jsonMapper.writeValueAsString(d1.payload())).doesNotContain(
                "SECRET_VAL_ALPHA", "918273", "TOP_SECRET",
                "DIFFERENT_SECRET_1", "BAD_PIN_VALUE_1", "DIFFERENT_SECRET_2", "BAD_PIN_VALUE_2");
    }

    @Test
    void persistsAndRotatesSchemaBaselineEntityWithJsonbAst() {
        UUID monitorId = UUID.randomUUID();
        SchemaAstNode astV1 = inferer.inferSample(jsonMapper.readTree("{\"status\":\"ok\",\"latency\":42}"));
        String fpV1 = inferer.fingerprintSha256(astV1);
        Instant now = Instant.now();

        SchemaBaselineEntity savedV1 = baselineRepository.saveAndFlush(
                new SchemaBaselineEntity(monitorId, 1, 5, astV1, fpV1, true, now));
        assertThat(savedV1.getId()).isNotNull();
        SchemaBaselineEntity active = baselineRepository.findByMonitorIdAndActiveTrue(monitorId).orElseThrow();
        assertThat(active.getVersion()).isEqualTo(1);
        assertThat(active.getFingerprintSha256()).isEqualTo(fpV1);
        assertThat(active.getSchemaAst()).isEqualTo(astV1);

        assertThat(baselineRepository.deactivateActiveForMonitor(monitorId, now.plusSeconds(10))).isEqualTo(1);
        assertThat(baselineRepository.findByMonitorIdAndActiveTrue(monitorId)).isEmpty();

        SchemaAstNode astV2 = inferer.inferSample(
                jsonMapper.readTree("{\"status\":\"ok\",\"latency\":42,\"region\":\"us-east\"}"));
        baselineRepository.saveAndFlush(new SchemaBaselineEntity(
                monitorId, 2, 5, astV2, inferer.fingerprintSha256(astV2), true, now.plusSeconds(11)));
        SchemaBaselineEntity latest = baselineRepository.findTopByMonitorIdOrderByVersionDesc(monitorId).orElseThrow();
        assertThat(latest.getVersion()).isEqualTo(2);
        assertThat(latest.isActive()).isTrue();
    }

    private SchemaAstNode buildMergedBaseline(List<String> payloads) {
        SchemaAstNode acc = inferer.inferSample(jsonMapper.readTree(payloads.get(0)));
        for (int i = 1; i < payloads.size(); i++) {
            acc = inferer.merge(acc, inferer.inferSample(jsonMapper.readTree(payloads.get(i))));
        }
        return acc;
    }

    private static String buildDynamicMapJson(int count, int val) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(',');
            sb.append("\"id_").append(i).append("\":").append(val);
        }
        return sb.append('}').toString();
    }
}
