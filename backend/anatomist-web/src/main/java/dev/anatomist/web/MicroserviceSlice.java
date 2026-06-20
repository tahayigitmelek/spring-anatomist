package dev.anatomist.web;

public record MicroserviceSlice(
        String name,
        long beanCount,
        long controllerCount,
        long serviceCount,
        long repositoryCount,
        long componentCount,
        long configurationCount,
        long endpointCount,
        long dtoCount,
        long entityCount,
        long propertyCount,
        long scheduledJobCount,
        long kafkaListenerCount,
        long externalCallCount,
        long externalTargetCount,
        long missingPropertyCount,
        long warningCount
) {
}
