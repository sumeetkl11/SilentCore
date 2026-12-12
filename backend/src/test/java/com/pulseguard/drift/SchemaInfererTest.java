package com.pulseguard.drift;

import com.pulseguard.drift.SchemaAstNode.NodeKind;
import com.pulseguard.drift.SchemaAstNode.PrimitiveType;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SchemaInfererTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final SchemaInferer inferer = new SchemaInferer(jsonMapper);

    @Test
    void infersValueFreeAstAndStripsAllPayloadSecrets() {
        String rawPayload = """
                {
                  "userEmail": "alice.topsecret@vault.example",
                  "apiToken": "sk_live_UNIQUE_SECRET_991188",
                  "retries": 424242,
                  "balance": 9876.54321,
                  "active": true,
                  "deletedAt": null,
                  "profile": {
                    "ssn": "999-88-7777",
                    "tier": "enterprise"
                  },
                  "tags": ["secret-tag-alpha", "secret-tag-beta"]
                }
                """;
        SchemaAstNode ast = inferer.inferSample(jsonMapper.readTree(rawPayload));

        assertThat(ast.nodeKind()).isEqualTo(NodeKind.OBJECT);
        assertThat(ast.observedCount()).isEqualTo(1);
        assertThat(ast.presenceRatio()).isEqualTo(1.0);
        assertThat(ast.children().get("userEmail").primitiveTypes()).containsExactly(PrimitiveType.STRING);
        assertThat(ast.children().get("retries").primitiveTypes()).containsExactly(PrimitiveType.INTEGER);
        assertThat(ast.children().get("balance").primitiveTypes()).containsExactly(PrimitiveType.NUMBER);
        assertThat(ast.children().get("active").primitiveTypes()).containsExactly(PrimitiveType.BOOLEAN);
        assertThat(ast.children().get("deletedAt").nullable()).isTrue();
        assertThat(ast.children().get("deletedAt").primitiveTypes()).containsExactly(PrimitiveType.NULL);
        assertThat(ast.children().get("profile").nodeKind()).isEqualTo(NodeKind.OBJECT);
        assertThat(ast.children().get("tags").nodeKind()).isEqualTo(NodeKind.ARRAY);
        assertThat(ast.children().get("tags").elementType().primitiveTypes()).containsExactly(PrimitiveType.STRING);

        String astJson = jsonMapper.writeValueAsString(ast);
        assertThat(astJson).doesNotContain(
                "alice.topsecret@vault.example",
                "sk_live_UNIQUE_SECRET_991188",
                "424242",
                "9876.54321",
                "999-88-7777",
                "enterprise",
                "secret-tag-alpha",
                "secret-tag-beta"
        );
    }

    @Test
    void mergesFiveSamplesUpdatingObservedCountPresenceRatioAndNullable() {
        List<String> payloads = List.of(
                """
                {"id": 1, "nickname": "neo", "amount": 10, "meta": {"ok": true}, "items": [{"sku": "A", "note": "n1"}]}
                """,
                """
                {"id": 2, "nickname": null, "amount": 12, "meta": {"ok": false}, "items": []}
                """,
                """
                {"id": 3, "amount": 15.5, "meta": {"ok": true}, "items": [{"sku": "B"}]}
                """,
                """
                {"id": 4, "nickname": "trinity", "amount": 20, "meta": null, "items": []}
                """,
                """
                {"id": 5, "amount": 25, "meta": {"ok": true}, "items": [{"sku": "C", "note": "n2"}]}
                """
        );

        SchemaAstNode baseline = inferer.inferSample(jsonMapper.readTree(payloads.get(0)));
        for (int i = 1; i < payloads.size(); i++) {
            baseline = inferer.merge(baseline, inferer.inferSample(jsonMapper.readTree(payloads.get(i))));
        }

        assertThat(baseline.observedCount()).isEqualTo(5);
        SchemaAstNode idNode = baseline.children().get("id");
        assertThat(idNode.observedCount()).isEqualTo(5);
        assertThat(idNode.presenceRatio()).isEqualTo(1.0);

        SchemaAstNode nickNode = baseline.children().get("nickname");
        assertThat(nickNode.observedCount()).isEqualTo(3);
        assertThat(nickNode.presenceRatio()).isEqualTo(0.6);
        assertThat(nickNode.nullable()).isTrue();
        assertThat(nickNode.primitiveTypes()).containsExactly(PrimitiveType.STRING);

        SchemaAstNode amountNode = baseline.children().get("amount");
        assertThat(amountNode.primitiveTypes()).containsExactly(PrimitiveType.NUMBER);

        SchemaAstNode metaNode = baseline.children().get("meta");
        assertThat(metaNode.nodeKind()).isEqualTo(NodeKind.OBJECT);
        assertThat(metaNode.nullable()).isTrue();
        assertThat(metaNode.children().get("ok").presenceRatio()).isEqualTo(1.0);

        SchemaAstNode itemsNode = baseline.children().get("items");
        assertThat(itemsNode.nodeKind()).isEqualTo(NodeKind.ARRAY);
        assertThat(itemsNode.elementType().nodeKind()).isEqualTo(NodeKind.OBJECT);
        assertThat(itemsNode.elementType().children().get("sku").presenceRatio()).isEqualTo(1.0);
        assertThat(itemsNode.elementType().children().get("note").presenceRatio()).isLessThan(1.0);
    }

    @Test
    void collapsesHighCardinalityObjectsOverFiftyKeysIntoMap() {
        StringBuilder singleLarge = new StringBuilder("{");
        for (int i = 0; i < 51; i++) {
            if (i > 0) singleLarge.append(',');
            singleLarge.append("\"dynKey_").append(i).append("\":{\"score\":").append(i).append("}");
        }
        singleLarge.append('}');

        SchemaAstNode mapAst = inferer.inferSample(jsonMapper.readTree(singleLarge.toString()));
        assertThat(mapAst.nodeKind()).isEqualTo(NodeKind.MAP);
        assertThat(mapAst.children()).isEmpty();
        assertThat(mapAst.elementType().nodeKind()).isEqualTo(NodeKind.OBJECT);
        assertThat(mapAst.elementType().children().get("score").primitiveTypes()).containsExactly(PrimitiveType.INTEGER);
        assertThat(jsonMapper.writeValueAsString(mapAst)).doesNotContain("dynKey_");

        SchemaAstNode partA = inferer.inferSample(buildObjectWithKeys("batchA_", 30));
        SchemaAstNode partB = inferer.inferSample(buildObjectWithKeys("batchB_", 30));
        assertThat(partA.nodeKind()).isEqualTo(NodeKind.OBJECT);
        assertThat(partB.nodeKind()).isEqualTo(NodeKind.OBJECT);

        SchemaAstNode mergedMap = inferer.merge(partA, partB);
        assertThat(mergedMap.nodeKind()).isEqualTo(NodeKind.MAP);
        assertThat(mergedMap.children()).isEmpty();
        assertThat(mergedMap.elementType().primitiveTypes()).containsExactly(PrimitiveType.STRING);
        assertThat(jsonMapper.writeValueAsString(mergedMap)).doesNotContain("batchA_", "batchB_");
    }

    @Test
    void handlesEmptyArraysNullRootsAndProducesCanonicalSha256Fingerprint() {
        SchemaAstNode emptyArr = inferer.inferSample(jsonMapper.readTree("[]"));
        assertThat(emptyArr.nodeKind()).isEqualTo(NodeKind.ARRAY_UNKNOWN);
        assertThat(emptyArr.elementType()).isNull();

        SchemaAstNode nullRoot = inferer.inferSample(jsonMapper.readTree("null"));
        assertThat(nullRoot.nodeKind()).isEqualTo(NodeKind.PRIMITIVE);
        assertThat(nullRoot.nullable()).isTrue();
        assertThat(nullRoot.primitiveTypes()).containsExactly(PrimitiveType.NULL);

        SchemaAstNode astA = inferer.inferSample(jsonMapper.readTree("""
                {"z": "secret-one", "a": {"y": 100, "x": true}, "list": [1, 2, 3]}
                """));
        SchemaAstNode astB = inferer.inferSample(jsonMapper.readTree("""
                {"a": {"x": false, "y": 999}, "list": [4], "z": "secret-two"}
                """));
        SchemaAstNode astDifferent = inferer.inferSample(jsonMapper.readTree("""
                {"a": {"x": false, "y": 999}, "list": ["str"], "z": "secret-two"}
                """));

        String fpA = inferer.fingerprintSha256(astA);
        String fpB = inferer.fingerprintSha256(astB);
        String fpDiff = inferer.fingerprintSha256(astDifferent);

        assertThat(fpA).matches("^[0-9a-f]{64}$").isEqualTo(fpB).isNotEqualTo(fpDiff);
        assertThatThrownBy(() -> inferer.inferSample(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> inferer.inferSample(jsonMapper.missingNode()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new ArrayList<>(astA.children().keySet())).containsExactly("a", "list", "z");
    }

    private JsonNode buildObjectWithKeys(String prefix, int count) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < count; i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(prefix).append(i).append("\":\"secret_").append(i).append('"');
        }
        sb.append('}');
        return jsonMapper.readTree(sb.toString());
    }
}
