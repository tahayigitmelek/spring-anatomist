package dev.anatomist.web;

import dev.anatomist.core.model.AnalysisResult;
import dev.anatomist.core.model.BeanModel;
import dev.anatomist.core.model.DtoModel;
import dev.anatomist.core.model.EndpointModel;
import dev.anatomist.core.model.EntityModel;
import dev.anatomist.core.model.ExternalServiceCallModel;
import dev.anatomist.core.model.KafkaListenerModel;
import dev.anatomist.core.model.PropertyModel;
import dev.anatomist.core.model.PropertyReferenceModel;
import dev.anatomist.core.model.ScheduledJobModel;
import dev.anatomist.spring.SpringProjectAnalyzer;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Controller
public class DashboardController {
    private final SpringProjectAnalyzer analyzer;
    private final AnalysisState state;

    public DashboardController(SpringProjectAnalyzer analyzer, AnalysisState state) {
        this.analyzer = analyzer;
        this.state = state;
    }

    @GetMapping("/")
    public String dashboard(Model model) {
        return renderDashboard(model, null, null);
    }

    @PostMapping("/analyze")
    public String analyze(@RequestParam("path") String path, Model model) {
        try {
            state.save(analyzer.analyze(Path.of(path)));
            return renderDashboard(model, "Analysis completed.", null);
        } catch (RuntimeException exception) {
            return renderDashboard(model, null, exception.getMessage());
        }
    }

    private String renderDashboard(Model model, String message, String error) {
        AnalysisResult result = state.currentResult();
        var summary = result.summary();
        long controllerCount = result.beans().stream()
                .filter(bean -> bean.beanType().equals("Controller") || bean.beanType().equals("RestController"))
                .count();
        long serviceCount = result.beans().stream().filter(bean -> bean.beanType().equals("Service")).count();
        long repositoryCount = result.beans().stream().filter(bean -> bean.beanType().equals("Repository")).count();
        long componentCount = result.beans().stream().filter(bean -> bean.beanType().equals("Component")).count();
        long configurationCount = result.beans().stream()
                .filter(bean -> bean.beanType().equals("Configuration") || bean.beanType().equals("SpringBootApplication"))
                .count();
        long entityCount = result.entities().size();
        long dtoCount = result.dtos().size();
        long dtoEntityMappingCount = result.dtoEntityMappings().size();
        long externalServiceCallCount = result.externalServiceCalls().size();
        long externalTargetCount = result.externalServiceCalls().stream()
                .map(call -> call.targetService().isBlank() ? "unknown" : call.targetService())
                .distinct()
                .count();
        long overviewCount = summaryCount(
                summary.beanCount(),
                summary.endpointCount(),
                entityCount,
                dtoCount,
                dtoEntityMappingCount,
                externalServiceCallCount,
                result.circularDependencies().size(),
                result.unusedBeans().size()
        );
        long apiCount = summaryCount(result.endpoints().size(), result.scheduledJobs().size(), result.kafkaListeners().size());
        long dtoTabCount = summaryCount(result.dtos().size(), result.dtoEntityMappings().size());
        long entityTabCount = summaryCount(result.entities().size());
        long missingPropertyCount = result.propertyReferences().stream().filter(reference -> !reference.resolved()).count();
        long overviewWarningCount = summaryCount(result.circularDependencies().size(), result.unusedBeans().size(), missingPropertyCount);
        long dtoWarningCount = dtoCount > 0 && dtoEntityMappingCount == 0 ? 1 : 0;
        long configTabCount = summaryCount(result.properties().size(), missingPropertyCount);
        long configWarningCount = missingPropertyCount;
        boolean hasEntityRelations = result.entities().stream().anyMatch(entity -> !entity.relations().isEmpty());
        List<Path> serviceRoots = detectServiceRoots(summary.rootPath(), result.beans());
        Map<String, String> beanServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.beans(), BeanModel::id, BeanModel::sourcePath);
        Map<String, String> endpointServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.endpoints(), EndpointModel::id, EndpointModel::sourcePath);
        Map<String, String> kafkaServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.kafkaListeners(), KafkaListenerModel::id, KafkaListenerModel::sourcePath);
        Map<String, String> scheduledJobServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.scheduledJobs(), ScheduledJobModel::id, ScheduledJobModel::sourcePath);
        Map<String, String> dtoServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.dtos(), DtoModel::id, DtoModel::sourcePath);
        Map<String, String> entityServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.entities(), EntityModel::id, EntityModel::sourcePath);
        Map<String, String> externalCallServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.externalServiceCalls(), ExternalServiceCallModel::owner, ExternalServiceCallModel::sourcePath);
        Map<String, String> propertyServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.properties(), PropertyModel::key, PropertyModel::sourceFile);
        Map<String, String> propertyReferenceServiceMap = serviceMap(summary.rootPath(), serviceRoots, result.propertyReferences(), PropertyReferenceModel::owner, PropertyReferenceModel::sourcePath);
        List<MicroserviceSlice> microserviceSlices = buildMicroserviceSlices(
                result.beans(),
                result.externalServiceCalls(),
                beanServiceMap,
                endpointServiceMap,
                kafkaServiceMap,
                scheduledJobServiceMap,
                dtoServiceMap,
                entityServiceMap,
                externalCallServiceMap,
                propertyServiceMap,
                propertyReferenceServiceMap
        );


        model.addAttribute("stored", state.current().orElse(null));
        model.addAttribute("result", result);
        model.addAttribute("summary", result.summary());
        model.addAttribute("missingPropertyReferences", result.propertyReferences().stream().filter(reference -> !reference.resolved()).toList());
        model.addAttribute("circularDependencies", result.circularDependencies());
        model.addAttribute("unusedBeans", result.unusedBeans());
        model.addAttribute("controllerCount", controllerCount);
        model.addAttribute("serviceCount", serviceCount);
        model.addAttribute("repositoryCount", repositoryCount);
        model.addAttribute("componentCount", componentCount);
        model.addAttribute("configurationCount", configurationCount);
        model.addAttribute("entityCount", entityCount);
        model.addAttribute("dtoCount", dtoCount);
        model.addAttribute("dtoEntityMappingCount", dtoEntityMappingCount);
        model.addAttribute("externalServiceCallCount", externalServiceCallCount);
        model.addAttribute("externalTargetCount", externalTargetCount);
        model.addAttribute("overviewTabCount", overviewCount);
        model.addAttribute("apiTabCount", apiCount);
        model.addAttribute("dtoTabCount", dtoTabCount);
        model.addAttribute("entityTabCount", entityTabCount);
        model.addAttribute("configTabCount", configTabCount);
        model.addAttribute("overviewWarningCount", overviewWarningCount);
        model.addAttribute("dtoWarningCount", dtoWarningCount);
        model.addAttribute("configWarningCount", configWarningCount);
        model.addAttribute("hasEntityRelations", hasEntityRelations);
        model.addAttribute("beanServiceMap", beanServiceMap);
        model.addAttribute("endpointServiceMap", endpointServiceMap);
        model.addAttribute("kafkaServiceMap", kafkaServiceMap);
        model.addAttribute("scheduledJobServiceMap", scheduledJobServiceMap);
        model.addAttribute("dtoServiceMap", dtoServiceMap);
        model.addAttribute("entityServiceMap", entityServiceMap);
        model.addAttribute("externalCallServiceMap", externalCallServiceMap);
        model.addAttribute("propertyServiceMap", propertyServiceMap);
        model.addAttribute("propertyReferenceServiceMap", propertyReferenceServiceMap);
        model.addAttribute("microserviceSlices", microserviceSlices);

        if (message != null) {
            model.addAttribute("message", message);
        }
        if (error != null) {
            model.addAttribute("error", error);
        }
        return "dashboard";
    }

    private long summaryCount(long... values) {
        long total = 0;
        for (long value : values) {
            total += value;
        }
        return total;
    }

    private <T> Map<String, String> serviceMap(
            Path rootPath,
            List<Path> serviceRoots,
            List<T> items,
            java.util.function.Function<T, String> idExtractor,
            java.util.function.Function<T, Path> pathExtractor
    ) {
        Map<String, String> services = new LinkedHashMap<>();
        for (T item : items) {
            services.put(idExtractor.apply(item), deriveServiceName(rootPath, serviceRoots, pathExtractor.apply(item)));
        }
        return services;
    }

    private List<Path> detectServiceRoots(Path rootPath, List<BeanModel> beans) {
        return beans.stream()
                .filter(bean -> "SpringBootApplication".equals(bean.beanType()))
                .map(BeanModel::sourcePath)
                .map(this::extractServiceRootFromSourcePath)
                .filter(path -> path != null && (rootPath == null || path.startsWith(rootPath.toAbsolutePath().normalize())))
                .distinct()
                .sorted()
                .toList();
    }

    private List<MicroserviceSlice> buildMicroserviceSlices(
            List<BeanModel> beans,
            List<ExternalServiceCallModel> externalServiceCalls,
            Map<String, String> beanServiceMap,
            Map<String, String> endpointServiceMap,
            Map<String, String> kafkaServiceMap,
            Map<String, String> scheduledJobServiceMap,
            Map<String, String> dtoServiceMap,
            Map<String, String> entityServiceMap,
            Map<String, String> externalCallServiceMap,
            Map<String, String> propertyServiceMap,
            Map<String, String> propertyReferenceServiceMap
    ) {
        Set<String> serviceNames = new TreeSet<>();
        serviceNames.addAll(beanServiceMap.values());
        serviceNames.addAll(endpointServiceMap.values());
        serviceNames.addAll(kafkaServiceMap.values());
        serviceNames.addAll(scheduledJobServiceMap.values());
        serviceNames.addAll(dtoServiceMap.values());
        serviceNames.addAll(entityServiceMap.values());
        serviceNames.addAll(externalCallServiceMap.values());
        serviceNames.addAll(propertyServiceMap.values());
        serviceNames.addAll(propertyReferenceServiceMap.values());

        return serviceNames.stream()
                .map(serviceName -> new MicroserviceSlice(
                        serviceName,
                        countByService(beanServiceMap, serviceName),
                        countBeansByType(beans, beanServiceMap, serviceName, "Controller", "RestController"),
                        countBeansByType(beans, beanServiceMap, serviceName, "Service"),
                        countBeansByType(beans, beanServiceMap, serviceName, "Repository"),
                        countBeansByType(beans, beanServiceMap, serviceName, "Component"),
                        countBeansByType(beans, beanServiceMap, serviceName, "Configuration", "SpringBootApplication"),
                        countByService(endpointServiceMap, serviceName),
                        countByService(dtoServiceMap, serviceName),
                        countByService(entityServiceMap, serviceName),
                        countByService(propertyServiceMap, serviceName),
                        countByService(scheduledJobServiceMap, serviceName),
                        countByService(kafkaServiceMap, serviceName),
                        countByService(externalCallServiceMap, serviceName),
                        countDistinctTargetsByService(externalServiceCalls, externalCallServiceMap, serviceName),
                        countByService(propertyReferenceServiceMap, serviceName),
                        countByService(propertyReferenceServiceMap, serviceName)
                ))
                .sorted(Comparator.comparing(MicroserviceSlice::name))
                .toList();
    }

    private long countByService(Map<String, String> serviceMap, String serviceName) {
        return serviceMap.values().stream().filter(serviceName::equals).count();
    }

    private long countDistinctTargetsByService(
            List<ExternalServiceCallModel> externalServiceCalls,
            Map<String, String> externalCallServiceMap,
            String serviceName
    ) {
        return externalServiceCalls.stream()
                .filter(call -> serviceName.equals(externalCallServiceMap.get(call.owner())))
                .map(ExternalServiceCallModel::targetService)
                .distinct()
                .count();
    }

    private long countBeansByType(List<BeanModel> beans, Map<String, String> beanServiceMap, String serviceName, String... beanTypes) {
        Set<String> types = Set.of(beanTypes);
        return beans.stream()
                .filter(bean -> types.contains(bean.beanType()))
                .filter(bean -> serviceName.equals(beanServiceMap.get(bean.id())))
                .count();
    }

    private String deriveServiceName(Path rootPath, List<Path> serviceRoots, Path sourcePath) {
        if (rootPath == null || sourcePath == null) {
            return "unknown";
        }
        Path normalizedRoot = rootPath.toAbsolutePath().normalize();
        Path normalizedSource = sourcePath.toAbsolutePath().normalize();
        Path current = Files.isDirectory(normalizedSource) ? normalizedSource : normalizedSource.getParent();

        Path anchoredRoot = serviceRoots.stream()
                .filter(current::startsWith)
                .max(Comparator.comparingInt(Path::getNameCount))
                .orElse(null);
        if (anchoredRoot != null && anchoredRoot.getFileName() != null) {
            return anchoredRoot.getFileName().toString();
        }

        while (current != null && current.startsWith(normalizedRoot)) {
            if (isModuleRoot(current, normalizedRoot, !serviceRoots.isEmpty())) {
                return current.equals(normalizedRoot) ? normalizedRoot.getFileName().toString() : current.getFileName().toString();
            }
            current = current.getParent();
        }

        return normalizedRoot.getFileName() != null ? normalizedRoot.getFileName().toString() : "unknown";
    }

    private Path extractServiceRootFromSourcePath(Path sourcePath) {
        if (sourcePath == null) {
            return null;
        }
        Path current = Files.isDirectory(sourcePath) ? sourcePath : sourcePath.getParent();
        while (current != null) {
            Path parent = current.getParent();
            if (current.getFileName() != null && "src".equals(current.getFileName().toString()) && parent != null) {
                return parent;
            }
            current = parent;
        }
        return Files.isDirectory(sourcePath) ? sourcePath : sourcePath.getParent();
    }

    private boolean isModuleRoot(Path candidate, Path rootPath, boolean ignoreRepositoryRoot) {
        if (candidate == null) {
            return false;
        }
        if (candidate.equals(rootPath)) {
            if (ignoreRepositoryRoot) {
                return false;
            }
            return true;
        }
        return Files.exists(candidate.resolve("pom.xml"))
                || Files.exists(candidate.resolve("build.gradle"))
                || Files.exists(candidate.resolve("build.gradle.kts"));
    }
}
