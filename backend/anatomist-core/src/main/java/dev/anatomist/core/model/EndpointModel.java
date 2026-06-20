package dev.anatomist.core.model;

import java.nio.file.Path;
import java.util.List;

public record EndpointModel(
        String id,
        String httpMethod,
        String path,
        String controllerClass,
        String methodName,
        String requestBodyType,
        String responseType,
        List<String> parameters,
        List<String> securityAnnotations,
        Path sourcePath
) {
}
