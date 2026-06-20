package dev.anatomist.core.model;

import java.nio.file.Path;
import java.util.List;

public record EntityModel(
        String id,
        String className,
        String packageName,
        String tableName,
        Path sourcePath,
        List<EntityFieldModel> fields,
        List<EntityRelationModel> relations,
        List<String> repositories
) {
}
