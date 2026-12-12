package com.pulseguard.drift;

import com.pulseguard.drift.SchemaAstNode.NodeKind;
import com.pulseguard.drift.SchemaAstNode.PrimitiveType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Infers and merges strictly value-free structural ASTs from Jackson 3 JSON payloads.
 */
@Component
public class SchemaInferer {

    public static final int MAX_STATIC_OBJECT_KEYS = 50;

    private final JsonMapper canonicalMapper;

    public SchemaInferer() {
        this(JsonMapper.builder().build());
    }

    @Autowired
    public SchemaInferer(JsonMapper jsonMapper) {
        this.canonicalMapper = jsonMapper.rebuild()
                .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
                .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                .build();
    }

    public SchemaAstNode inferSample(JsonNode root) {
        if (root == null || root.isMissingNode()) {
            throw new IllegalArgumentException("JSON root node must not be null or missing");
        }
        return inferNode(root);
    }

    public SchemaAstNode mergeAll(List<SchemaAstNode> samples) {
        if (samples == null || samples.isEmpty()) {
            throw new IllegalArgumentException("At least one sample AST is required");
        }
        SchemaAstNode acc = samples.get(0);
        for (int i = 1; i < samples.size(); i++) {
            acc = merge(acc, samples.get(i));
        }
        return acc;
    }

    public SchemaAstNode merge(SchemaAstNode existing, SchemaAstNode sample) {
        if (existing == null) return sample;
        if (sample == null) return existing;
        int totalObserved = existing.observedCount() + sample.observedCount();
        boolean nullable = existing.nullable() || sample.nullable();

        if (existing.nullOnly() && sample.nullOnly()) {
            return SchemaAstNode.primitive(Set.of(PrimitiveType.NULL), true, 1.0, totalObserved);
        }
        if (existing.nullOnly()) return sample.withNullableAndObserved(true, totalObserved);
        if (sample.nullOnly()) return existing.withNullableAndObserved(true, totalObserved);

        if (existing.nodeKind() == NodeKind.PRIMITIVE && sample.nodeKind() == NodeKind.PRIMITIVE) {
            return mergePrimitives(existing, sample, nullable, totalObserved);
        }
        if (existing.nodeKind() == NodeKind.OBJECT && sample.nodeKind() == NodeKind.OBJECT) {
            return mergeObjects(existing, sample, nullable, totalObserved);
        }
        if (isMapOrObject(existing.nodeKind()) && isMapOrObject(sample.nodeKind())) {
            SchemaAstNode element = merge(extractMapOrObjectElement(existing), extractMapOrObjectElement(sample));
            return SchemaAstNode.map(totalObserved, 1.0, nullable, element);
        }
        if (isArrayKind(existing.nodeKind()) && isArrayKind(sample.nodeKind())) {
            return mergeArrays(existing, sample, nullable, totalObserved);
        }
        SchemaAstNode preferred = precedence(existing.nodeKind()) >= precedence(sample.nodeKind()) ? existing : sample;
        return preferred.withNullableAndObserved(nullable, totalObserved);
    }

    public String fingerprintSha256(SchemaAstNode ast) {
        Objects.requireNonNull(ast, "SchemaAstNode must not be null");
        byte[] canonical = canonicalMapper.writeValueAsString(CanonicalAst.from(ast)).getBytes(StandardCharsets.UTF_8);
        return sha256Hex(canonical);
    }

    static String sha256Hex(byte[] input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private SchemaAstNode inferNode(JsonNode node) {
        if (node.isObject()) {
            if (node.size() > MAX_STATIC_OBJECT_KEYS) {
                return SchemaAstNode.map(1, 1.0, false, collapseJsonNodes(node.values()));
            }
            TreeMap<String, SchemaAstNode> children = new TreeMap<>();
            for (Map.Entry<String, JsonNode> entry : node.properties()) {
                children.put(entry.getKey(), inferNode(entry.getValue()));
            }
            return SchemaAstNode.object(1, 1.0, false, children);
        }
        if (node.isArray()) {
            if (node.isEmpty()) return SchemaAstNode.arrayUnknown(1, 1.0, false);
            return SchemaAstNode.array(1, 1.0, false, collapseJsonNodes(node.values()));
        }
        if (node.isNull()) return SchemaAstNode.primitive(Set.of(PrimitiveType.NULL), true, 1.0, 1);
        if (node.isBoolean()) return SchemaAstNode.primitive(Set.of(PrimitiveType.BOOLEAN), false, 1.0, 1);
        if (node.isNumber()) {
            PrimitiveType numType = node.isIntegralNumber() ? PrimitiveType.INTEGER : PrimitiveType.NUMBER;
            return SchemaAstNode.primitive(Set.of(numType), false, 1.0, 1);
        }
        return SchemaAstNode.primitive(Set.of(PrimitiveType.STRING), false, 1.0, 1);
    }

    private SchemaAstNode mergePrimitives(
            SchemaAstNode existing, SchemaAstNode sample, boolean nullable, int totalObserved) {
        EnumSet<PrimitiveType> types = EnumSet.noneOf(PrimitiveType.class);
        types.addAll(existing.primitiveTypes());
        types.addAll(sample.primitiveTypes());
        if (types.size() > 1) types.remove(PrimitiveType.NULL);
        if (types.contains(PrimitiveType.INTEGER) && types.contains(PrimitiveType.NUMBER)) {
            types.remove(PrimitiveType.INTEGER);
        }
        return SchemaAstNode.primitive(types, nullable, 1.0, totalObserved);
    }

    private SchemaAstNode mergeObjects(
            SchemaAstNode existing, SchemaAstNode sample, boolean nullable, int totalObserved) {
        TreeMap<String, SchemaAstNode> merged = new TreeMap<>();
        Set<String> allKeys = new TreeSet<>(existing.children().keySet());
        allKeys.addAll(sample.children().keySet());
        for (String key : allKeys) {
            SchemaAstNode left = existing.children().get(key);
            SchemaAstNode right = sample.children().get(key);
            SchemaAstNode combined = (left != null && right != null) ? merge(left, right)
                    : (left != null ? left : right);
            merged.put(key, combined.withPresence(ratio(combined.observedCount(), totalObserved), combined.observedCount()));
        }
        if (merged.size() > MAX_STATIC_OBJECT_KEYS) {
            return SchemaAstNode.map(totalObserved, 1.0, nullable, collapseAstNodes(merged.values()));
        }
        return SchemaAstNode.object(totalObserved, 1.0, nullable, merged);
    }

    private SchemaAstNode mergeArrays(
            SchemaAstNode existing, SchemaAstNode sample, boolean nullable, int totalObserved) {
        if (existing.nodeKind() == NodeKind.ARRAY_UNKNOWN && sample.nodeKind() == NodeKind.ARRAY_UNKNOWN) {
            return SchemaAstNode.arrayUnknown(totalObserved, 1.0, nullable);
        }
        if (existing.nodeKind() == NodeKind.ARRAY_UNKNOWN) {
            return SchemaAstNode.array(totalObserved, 1.0, nullable, sample.elementType());
        }
        if (sample.nodeKind() == NodeKind.ARRAY_UNKNOWN) {
            return SchemaAstNode.array(totalObserved, 1.0, nullable, existing.elementType());
        }
        return SchemaAstNode.array(totalObserved, 1.0, nullable, merge(existing.elementType(), sample.elementType()));
    }

    private SchemaAstNode extractMapOrObjectElement(SchemaAstNode node) {
        return node.nodeKind() == NodeKind.MAP ? node.elementType() : collapseAstNodes(node.children().values());
    }

    private SchemaAstNode collapseJsonNodes(Collection<JsonNode> nodes) {
        SchemaAstNode acc = null;
        for (JsonNode n : nodes) acc = merge(acc, inferNode(n));
        return acc;
    }

    private SchemaAstNode collapseAstNodes(Collection<SchemaAstNode> nodes) {
        SchemaAstNode acc = null;
        for (SchemaAstNode n : nodes) acc = merge(acc, n);
        return acc;
    }

    private static boolean isMapOrObject(NodeKind kind) {
        return kind == NodeKind.MAP || kind == NodeKind.OBJECT;
    }

    private static boolean isArrayKind(NodeKind kind) {
        return kind == NodeKind.ARRAY || kind == NodeKind.ARRAY_UNKNOWN;
    }

    private static int precedence(NodeKind kind) {
        return switch (kind) {
            case OBJECT -> 4;
            case MAP -> 3;
            case ARRAY -> 2;
            case ARRAY_UNKNOWN -> 1;
            case PRIMITIVE -> 0;
        };
    }

    private static double ratio(int count, int total) {
        return total <= 0 ? 0.0 : (count >= total ? 1.0 : Math.min(1.0, Math.max(0.0, (double) count / total)));
    }

    private record CanonicalAst(
            NodeKind nodeKind,
            Set<PrimitiveType> primitiveTypes,
            boolean nullable,
            double presenceRatio,
            SortedMap<String, CanonicalAst> children,
            CanonicalAst elementType) {
        static CanonicalAst from(SchemaAstNode n) {
            if (n == null) return null;
            SortedMap<String, CanonicalAst> kids = new TreeMap<>();
            n.children().forEach((k, v) -> kids.put(k, from(v)));
            return new CanonicalAst(n.nodeKind(), n.primitiveTypes(), n.nullable(),
                    n.presenceRatio(), kids, from(n.elementType()));
        }
    }
}
