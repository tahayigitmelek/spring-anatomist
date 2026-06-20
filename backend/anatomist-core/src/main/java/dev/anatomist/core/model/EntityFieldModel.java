package dev.anatomist.core.model;

public record EntityFieldModel(
        String name,
        String type,
        String columnName,
        boolean id,
        boolean nullable,
        String relationType,
        String targetEntity
) {
}
