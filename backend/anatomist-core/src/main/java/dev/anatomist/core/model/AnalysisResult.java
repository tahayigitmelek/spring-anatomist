package dev.anatomist.core.model;

import java.util.List;

public record AnalysisResult(
        ProjectSummary summary,
        List<BeanModel> beans,
        List<EndpointModel> endpoints,
        List<KafkaListenerModel> kafkaListeners,
        List<ScheduledJobModel> scheduledJobs,
        List<PropertyModel> properties,
        List<PropertyReferenceModel> propertyReferences,
        List<CircularDependencyModel> circularDependencies,
        List<BeanModel> unusedBeans,
        List<EntityModel> entities,
        List<DtoModel> dtos,
        List<DtoEntityMappingModel> dtoEntityMappings,
        List<ExternalServiceCallModel> externalServiceCalls,
        List<ServiceDependencyModel> serviceDependencies,
        List<DependencyEdge> dependencyGraph
) {
    public static AnalysisResult empty() {
        ProjectSummary summary = new ProjectSummary("", null, "unknown", "unknown", "unknown", 0, 0, 0, 0, 0, 0, 0, 0);
        return new AnalysisResult(summary, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
    }
}
