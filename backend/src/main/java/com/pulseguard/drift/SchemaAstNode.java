package com.pulseguard.drift;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Value-free structural AST node representing JSON shape without literal payload values.
 */
public record SchemaAstNode(
        NodeKind nodeKind,
        Set<PrimitiveType> primitiveTypes,
        boolean nullable,
        double presenceRatio,
        int observedCount,
        SortedMap<String, SchemaAstNode> children,
        SchemaAstNode elementType
) {

    public enum NodeKind {
        OBJECT, ARRAY, PRIMITIVE, MAP, ARRAY_UNKNOWN
    }

    public enum PrimitiveType {
        STRING, INTEGER, NUMBER, BOOLEAN, NULL
    }

    public SchemaAstNode {
        Objects.requireNonNull(nodeKind, "nodeKind must not be null");
        if (Double.isNaN(presenceRatio) || presenceRatio < 0.0 || presenceRatio > 1.0) {
            throw new IllegalArgumentException("presenceRatio must be between 0.0 and 1.0");
        }
        if (observedCount < 0) {
            throw new IllegalArgumentException("observedCount must not be negative");
        }
        presenceRatio = presenceRatio == 0.0 ? 0.0 : presenceRatio;
        primitiveTypes = (primitiveTypes == null || primitiveTypes.isEmpty())
                ? Collections.emptySet()
                : Collections.unmodifiableSet(EnumSet.copyOf(primitiveTypes));
        children = (children == null || children.isEmpty())
                ? Collections.emptySortedMap()
                : Collections.unmodifiableSortedMap(new TreeMap<>(children));
    }

    public static SchemaAstNode object(
            int observedCount, double presenceRatio, boolean nullable, SortedMap<String, SchemaAstNode> children) {
        return new SchemaAstNode(NodeKind.OBJECT, Set.of(), nullable, presenceRatio, observedCount, children, null);
    }

    public static SchemaAstNode array(
            int observedCount, double presenceRatio, boolean nullable, SchemaAstNode elementType) {
        return new SchemaAstNode(NodeKind.ARRAY, Set.of(), nullable, presenceRatio, observedCount, null, elementType);
    }

    public static SchemaAstNode arrayUnknown(int observedCount, double presenceRatio, boolean nullable) {
        return new SchemaAstNode(NodeKind.ARRAY_UNKNOWN, Set.of(), nullable, presenceRatio, observedCount, null, null);
    }

    public static SchemaAstNode map(
            int observedCount, double presenceRatio, boolean nullable, SchemaAstNode elementType) {
        return new SchemaAstNode(NodeKind.MAP, Set.of(), nullable, presenceRatio, observedCount, null, elementType);
    }

    public static SchemaAstNode primitive(
            Set<PrimitiveType> primitiveTypes, boolean nullable, double presenceRatio, int observedCount) {
        return new SchemaAstNode(NodeKind.PRIMITIVE, primitiveTypes, nullable, presenceRatio, observedCount, null, null);
    }

    public boolean nullOnly() {
        return nodeKind == NodeKind.PRIMITIVE
                && primitiveTypes.size() == 1
                && primitiveTypes.contains(PrimitiveType.NULL);
    }

    public SchemaAstNode withPresence(double nextRatio, int nextObservedCount) {
        return new SchemaAstNode(
                nodeKind, primitiveTypes, nullable, nextRatio, nextObservedCount, children, elementType);
    }

    public SchemaAstNode withNullableAndObserved(boolean nextNullable, int nextObservedCount) {
        if (nodeKind != NodeKind.OBJECT || children.isEmpty()) {
            return new SchemaAstNode(
                    nodeKind, primitiveTypes, nextNullable, presenceRatio, nextObservedCount, children, elementType);
        }
        // Keep required-vs-optional ratios stable when a sibling sample had null for this object.
        TreeMap<String, SchemaAstNode> rescaled = new TreeMap<>();
        for (var entry : children.entrySet()) {
            SchemaAstNode child = entry.getValue();
            int scaledObs = child.presenceRatio() >= 1.0
                    ? nextObservedCount
                    : Math.min(nextObservedCount - 1, Math.max(1, (int) Math.round(child.presenceRatio() * nextObservedCount)));
            rescaled.put(entry.getKey(), child.withPresence(child.presenceRatio(), scaledObs));
        }
        return new SchemaAstNode(
                nodeKind, primitiveTypes, nextNullable, presenceRatio, nextObservedCount, rescaled, elementType);
    }
}
