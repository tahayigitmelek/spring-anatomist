package dev.anatomist.core.model;

public record DependencyModel(
        String type,
        String name,
        String injectionType,
        String qualifier,
        boolean optional
) {
}
