package dev.anatomist.core.model;

import java.nio.file.Path;

public record ScheduledJobModel(
        String id,
        String className,
        String methodName,
        String cron,
        String fixedRate,
        String fixedDelay,
        String initialDelay,
        String profile,
        Path sourcePath
) {
}
