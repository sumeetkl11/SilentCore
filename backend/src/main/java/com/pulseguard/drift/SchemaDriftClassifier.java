package com.pulseguard.drift;

import com.pulseguard.drift.SchemaAstNode.NodeKind;
import com.pulseguard.drift.SchemaAstNode.PrimitiveType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Compares a candidate structural AST (or non-JSON marker) against an active baseline AST.
 */
@Component
public class SchemaDriftClassifier {

    public enum DriftSeverity {
        NONE, LEARNING, INFO, WARNING, BREAKING
    }

    public record StructuralDiffItem(
            String path, String changeType, String expectedType, String actualType, DriftSeverity severity) {
    }

    public record StructuralDiffPayload(String diffFingerprint, List<StructuralDiffItem> changes) {
    }

    public record DriftClassification(DriftSeverity severity, StructuralDiffPayload payload) {
        public String diffFingerprint() {
            return payload.diffFingerprint();
        }

        public List<StructuralDiffItem> changes() {
            return payload.changes();
        }
    }

    private static final Comparator<StructuralDiffItem> ITEM_ORDER = Comparator
            .comparing(StructuralDiffItem::path)
            .thenComparing(StructuralDiffItem::changeType)
            .thenComparing(StructuralDiffItem::expectedType)
            .thenComparing(StructuralDiffItem::actualType)
            .thenComparing(StructuralDiffItem::severity);

    private final JsonMapper canonicalMapper;

    public SchemaDriftClassifier() {
        this(JsonMapper.builder().build());
    }

    @Autowired
    public SchemaDriftClassifier(JsonMapper jsonMapper) {
        this.canonicalMapper = jsonMapper.rebuild()
                .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
                .build();
    }

    public DriftClassification classify(SchemaAstNode baseline, SchemaAstNode candidate) {
        return classify(baseline, candidate, false);
    }

    public DriftClassification classifyNonJson(SchemaAstNode baseline) {
        return classify(baseline, null, true);
    }

    public DriftClassification classify(SchemaAstNode baseline, SchemaAstNode candidate, boolean nonJsonResponse) {
        Objects.requireNonNull(baseline, "baseline SchemaAstNode must not be null");
        Set<StructuralDiffItem> uniqueChanges = new LinkedHashSet<>();
        if (nonJsonResponse) {
            uniqueChanges.add(new StructuralDiffItem(
                    "$", "NON_JSON_RESPONSE", describeType(baseline), "NON_JSON", DriftSeverity.BREAKING));
        } else {
            Objects.requireNonNull(candidate, "candidate SchemaAstNode must not be null");
            compareNodes(baseline, candidate, "$", uniqueChanges);
        }

        List<StructuralDiffItem> sorted = new ArrayList<>(uniqueChanges);
        sorted.sort(ITEM_ORDER);
        List<StructuralDiffItem> immutableChanges = List.copyOf(sorted);
        DriftSeverity overall = immutableChanges.stream()
                .map(StructuralDiffItem::severity)
                .max(Comparator.comparingInt(Enum::ordinal))
                .orElse(DriftSeverity.NONE);
        String diffFingerprint = SchemaInferer.sha256Hex(
                canonicalMapper.writeValueAsString(immutableChanges).getBytes(StandardCharsets.UTF_8));
        return new DriftClassification(overall, new StructuralDiffPayload(diffFingerprint, immutableChanges));
    }

    private void compareNodes(
            SchemaAstNode base, SchemaAstNode cand, String path, Set<StructuralDiffItem> changes) {
        if (cand.nullOnly()) {
            if (!base.nullOnly() && !base.nullable()) {
                DriftSeverity sev = base.presenceRatio() >= 1.0 ? DriftSeverity.WARNING : DriftSeverity.INFO;
                changes.add(new StructuralDiffItem(path, "NULLABLE_CHANGED", describeType(base), "NULL", sev));
            }
            return;
        }
        if (base.nullOnly()) {
            changes.add(new StructuralDiffItem(path, "TYPE_SPECIALIZED", "NULL", describeType(cand), DriftSeverity.INFO));
            return;
        }
        if (isArrayKind(base.nodeKind()) && isArrayKind(cand.nodeKind())) {
            compareNullableWidening(base, cand, path, changes);
            if (base.nodeKind() == NodeKind.ARRAY && cand.nodeKind() == NodeKind.ARRAY) {
                compareNodes(base.elementType(), cand.elementType(), path + "[*]", changes);
            }
            return;
        }
        if (base.nodeKind() == NodeKind.MAP && cand.nodeKind() == NodeKind.MAP) {
            compareNullableWidening(base, cand, path, changes);
            compareNodes(base.elementType(), cand.elementType(), path + ".*", changes);
            return;
        }
        if (base.nodeKind() == NodeKind.MAP && cand.nodeKind() == NodeKind.OBJECT) {
            compareNullableWidening(base, cand, path, changes);
            if (base.elementType() != null) {
                for (SchemaAstNode child : cand.children().values()) {
                    compareNodes(base.elementType(), child, path + ".*", changes);
                }
            }
            return;
        }
        if (base.nodeKind() != cand.nodeKind()) {
            changes.add(new StructuralDiffItem(
                    path, "CONTAINER_CHANGED", base.nodeKind().name(), cand.nodeKind().name(), DriftSeverity.BREAKING));
            return;
        }
        if (base.nodeKind() == NodeKind.PRIMITIVE) {
            comparePrimitives(base, cand, path, changes);
            return;
        }
        compareObjects(base, cand, path, changes);
    }

    private void compareObjects(
            SchemaAstNode base, SchemaAstNode cand, String path, Set<StructuralDiffItem> changes) {
        compareNullableWidening(base, cand, path, changes);
        for (var entry : base.children().entrySet()) {
            SchemaAstNode baseChild = entry.getValue();
            String childPath = path + "." + entry.getKey();
            SchemaAstNode candChild = cand.children().get(entry.getKey());
            if (candChild == null) {
                boolean required = baseChild.presenceRatio() >= 1.0;
                changes.add(new StructuralDiffItem(
                        childPath,
                        required ? "REQUIRED_FIELD_REMOVED" : "OPTIONAL_FIELD_OMITTED",
                        describeType(baseChild),
                        "MISSING",
                        required ? DriftSeverity.BREAKING : DriftSeverity.INFO));
            } else {
                compareNodes(baseChild, candChild, childPath, changes);
            }
        }
        for (var entry : cand.children().entrySet()) {
            if (!base.children().containsKey(entry.getKey())) {
                changes.add(new StructuralDiffItem(
                        path + "." + entry.getKey(),
                        "NEW_OPTIONAL_FIELD",
                        "MISSING",
                        describeType(entry.getValue()),
                        DriftSeverity.INFO));
            }
        }
    }

    private void comparePrimitives(
            SchemaAstNode base, SchemaAstNode cand, String path, Set<StructuralDiffItem> changes) {
        String expected = describeType(base);
        for (PrimitiveType actual : cand.primitiveTypes()) {
            if (actual == PrimitiveType.NULL || base.primitiveTypes().contains(actual)) continue;
            if (actual == PrimitiveType.INTEGER && base.primitiveTypes().contains(PrimitiveType.NUMBER)) continue;
            if (actual == PrimitiveType.NUMBER && base.primitiveTypes().contains(PrimitiveType.INTEGER)) {
                changes.add(new StructuralDiffItem(path, "NUMERIC_WIDENING", expected, "NUMBER", DriftSeverity.WARNING));
            } else {
                changes.add(new StructuralDiffItem(
                        path, "TYPE_CHANGED", expected, describeType(cand), DriftSeverity.BREAKING));
            }
        }
        compareNullableWidening(base, cand, path, changes);
    }

    private static void compareNullableWidening(
            SchemaAstNode base, SchemaAstNode cand, String path, Set<StructuralDiffItem> changes) {
        if (!base.nullable() && cand.nullable()) {
            DriftSeverity sev = base.presenceRatio() >= 1.0 ? DriftSeverity.WARNING : DriftSeverity.INFO;
            String expected = describeType(base);
            changes.add(new StructuralDiffItem(path, "NULLABLE_CHANGED", expected, expected + "|NULL", sev));
        }
    }

    private static boolean isArrayKind(NodeKind kind) {
        return kind == NodeKind.ARRAY || kind == NodeKind.ARRAY_UNKNOWN;
    }

    private static String describeType(SchemaAstNode node) {
        if (node.nodeKind() != NodeKind.PRIMITIVE || node.primitiveTypes().isEmpty()) {
            return node.nodeKind().name();
        }
        return node.primitiveTypes().stream().map(Enum::name).collect(Collectors.joining("|"));
    }
}
