package dev.anatomist.core.model;

import java.nio.file.Path;

public record ExternalServiceCallModel(
        String sourceComponent,
        String owner,
        String clientType,
        String targetService,
        String httpMethod,
        String endpoint,
        Path sourcePath
) {
}
