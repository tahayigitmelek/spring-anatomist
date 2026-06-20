package dev.anatomist.core.model;

import java.nio.file.Path;

public record PropertyReferenceModel(
        String key,
        String owner,
        Path sourcePath,
        String referenceType,
        boolean resolved
) {
}
