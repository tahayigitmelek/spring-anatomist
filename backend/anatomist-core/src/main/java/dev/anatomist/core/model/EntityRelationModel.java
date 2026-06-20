package dev.anatomist.core.model;

public record EntityRelationModel(
        String sourceEntity,
        String targetEntity,
        String relationType,
        String fieldName,
        String mappedBy
) {
}
