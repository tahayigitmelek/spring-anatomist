package dev.anatomist.core.model;

import java.nio.file.Path;
import java.util.List;

public record DtoModel(
        String id,
        String className,
        String packageName,
        Path sourcePath,
        List<DtoFieldModel> fields,
        List<DtoUsageModel> usages
) {
}
