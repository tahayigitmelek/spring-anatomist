package dev.anatomist.core.model;

public record DtoEntityMappingModel(
        String fromType,
        String toType,
        String direction,
        String owner,
        String channel
) {
}
