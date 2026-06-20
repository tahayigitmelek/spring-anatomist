package dev.anatomist.core.model;

import java.nio.file.Path;
import java.util.List;

public record KafkaListenerModel(
        String id,
        String className,
        String methodName,
        List<String> topics,
        String groupId,
        String containerFactory,
        String messageType,
        Path sourcePath
) {
}
