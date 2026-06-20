package dev.anatomist.core.model;

public record ServiceDependencyModel(
        String fromService,
        String toService,
        String injectionType
) {
}
