package dev.anatomist.core.model;

import java.nio.file.Path;

public record ProjectSummary(
        String projectName,
        Path rootPath,
        String buildTool,
        String javaVersion,
        String springBootVersion,
        int moduleCount,
        int javaFileCount,
        int beanCount,
        int endpointCount,
        int kafkaListenerCount,
        int scheduledJobCount,
        int repositoryCount,
        int propertyCount
) {
}
