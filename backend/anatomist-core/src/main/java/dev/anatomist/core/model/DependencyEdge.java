package dev.anatomist.core.model;

public record DependencyEdge(
        String fromBean,
        String toType,
        String injectionType
) {
}
