package dev.anatomist.web;

import dev.anatomist.core.model.AnalysisResult;
import dev.anatomist.core.model.BeanModel;
import dev.anatomist.core.model.EndpointModel;
import dev.anatomist.core.model.EntityModel;
import dev.anatomist.core.model.DtoModel;
import dev.anatomist.core.model.PropertyModel;
import dev.anatomist.core.model.PropertyReferenceModel;
import dev.anatomist.core.model.ScheduledJobModel;
import dev.anatomist.core.model.KafkaListenerModel;
import dev.anatomist.core.model.ExternalServiceCallModel;
import dev.anatomist.core.model.ServiceDependencyModel;
import dev.anatomist.core.model.CircularDependencyModel;
import dev.anatomist.core.model.DependencyEdge;
import dev.anatomist.core.model.ProjectSummary;
import dev.anatomist.spring.SpringProjectAnalyzer;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class ApiController {

    private final SpringProjectAnalyzer analyzer;
    private final AnalysisState state;

    public ApiController(SpringProjectAnalyzer analyzer, AnalysisState state) {
        this.analyzer = analyzer;
        this.state = state;
    }

    @GetMapping("/state")
    public ResponseEntity<?> getState() {
        if (state.current().isPresent()) {
            AnalysisResult result = state.currentResult();
            List<ModuleInfo> modules = detectModules(result);
            return ResponseEntity.ok(Map.of(
                    "stored", state.current().get(),
                    "result", result,
                    "modules", modules
            ));
        }
        return ResponseEntity.ok(Map.of("stored", false));
    }

    @PostMapping("/analyze")
    public ResponseEntity<?> analyze(@RequestBody Map<String, String> payload) {
        String path = payload.get("path");
        if (path == null || path.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Path is required"));
        }
        try {
            StoredAnalysis stored = state.save(analyzer.analyze(Path.of(path)));
            AnalysisResult result = state.currentResult();
            List<ModuleInfo> modules = detectModules(result);
            return ResponseEntity.ok(Map.of(
                    "stored", stored,
                    "result", result,
                    "modules", modules
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/clear")
    public ResponseEntity<?> clear() {
        state.clear();
        return ResponseEntity.ok(Map.of("cleared", true));
    }

    @GetMapping("/modules/{moduleName}")
    public ResponseEntity<?> getModuleData(@PathVariable("moduleName") String moduleName) {
        if (state.current().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No analysis available"));
        }
        AnalysisResult result = state.currentResult();
        AnalysisResult filtered = filterByModule(result, moduleName);
        return ResponseEntity.ok(filtered);
    }

    private List<ModuleInfo> detectModules(AnalysisResult result) {
        if (result.summary() == null || result.summary().rootPath() == null) {
            return List.of();
        }
        Path rootPath = result.summary().rootPath();

        // Collect all source paths from beans and endpoints
        Set<String> moduleNames = new LinkedHashSet<>();
        for (BeanModel bean : result.beans()) {
            if (bean.sourcePath() != null) {
                detectModuleName(rootPath, bean.sourcePath()).ifPresent(moduleNames::add);
            }
        }
        for (EndpointModel endpoint : result.endpoints()) {
            if (endpoint.sourcePath() != null) {
                detectModuleName(rootPath, endpoint.sourcePath()).ifPresent(moduleNames::add);
            }
        }

        if (moduleNames.size() <= 1) {
            // Single module project - return just the project name
            return List.of(new ModuleInfo(
                    result.summary().projectName(),
                    result.beans().size(),
                    result.endpoints().size(),
                    result.entities().size(),
                    result.dtos().size()
            ));
        }

        List<ModuleInfo> modules = new ArrayList<>();
        for (String moduleName : moduleNames) {
            AnalysisResult filtered = filterByModule(result, moduleName);
            modules.add(new ModuleInfo(
                    moduleName,
                    filtered.beans().size(),
                    filtered.endpoints().size(),
                    filtered.entities().size(),
                    filtered.dtos().size()
            ));
        }
        return modules;
    }

    private Optional<String> detectModuleName(Path rootPath, Path sourcePath) {
        try {
            Path relative = rootPath.relativize(sourcePath.toAbsolutePath().normalize());
            // The first directory component is the module name
            // e.g. "user-service/src/main/java/..." -> "user-service"
            if (relative.getNameCount() > 1) {
                String first = relative.getName(0).toString();
                // Skip if it's a direct src directory (not a module)
                if (!first.equals("src")) {
                    return Optional.of(first);
                }
            }
        } catch (Exception ignored) {
        }
        return Optional.empty();
    }

    private AnalysisResult filterByModule(AnalysisResult result, String moduleName) {
        if (result.summary() == null || result.summary().rootPath() == null) {
            return result;
        }
        Path rootPath = result.summary().rootPath();

        List<BeanModel> beans = result.beans().stream()
                .filter(b -> b.sourcePath() != null && belongsToModule(rootPath, b.sourcePath(), moduleName))
                .toList();
        Set<String> beanClassNames = beans.stream().map(BeanModel::className).collect(Collectors.toSet());

        List<EndpointModel> endpoints = result.endpoints().stream()
                .filter(e -> e.sourcePath() != null && belongsToModule(rootPath, e.sourcePath(), moduleName))
                .toList();

        List<EntityModel> entities = result.entities().stream()
                .filter(e -> e.sourcePath() != null && belongsToModule(rootPath, e.sourcePath(), moduleName))
                .toList();

        List<DtoModel> dtos = result.dtos().stream()
                .filter(d -> d.sourcePath() != null && belongsToModule(rootPath, d.sourcePath(), moduleName))
                .toList();

        List<PropertyModel> properties = result.properties().stream()
                .filter(p -> p.sourceFile() != null && belongsToModule(rootPath, p.sourceFile(), moduleName))
                .toList();

        List<PropertyReferenceModel> propertyRefs = result.propertyReferences().stream()
                .filter(pr -> pr.sourcePath() != null && belongsToModule(rootPath, pr.sourcePath(), moduleName))
                .toList();

        List<ScheduledJobModel> scheduledJobs = result.scheduledJobs().stream()
                .filter(sj -> sj.sourcePath() != null && belongsToModule(rootPath, sj.sourcePath(), moduleName))
                .toList();

        List<KafkaListenerModel> kafkaListeners = result.kafkaListeners().stream()
                .filter(kl -> kl.sourcePath() != null && belongsToModule(rootPath, kl.sourcePath(), moduleName))
                .toList();

        List<ExternalServiceCallModel> externalCalls = result.externalServiceCalls().stream()
                .filter(ec -> beanClassNames.contains(ec.sourceComponent()) || belongsToModuleByOwner(rootPath, ec.owner(), moduleName, result))
                .toList();

        List<ServiceDependencyModel> serviceDeps = result.serviceDependencies().stream()
                .filter(sd -> beanClassNames.contains(sd.fromService()) || beanClassNames.contains(sd.toService()))
                .toList();

        List<CircularDependencyModel> circularDeps = result.circularDependencies().stream()
                .filter(cd -> cd.beanPath().stream().anyMatch(c -> beans.stream().anyMatch(b -> b.id().equals(c))))
                .toList();

        List<BeanModel> unusedBeans = result.unusedBeans().stream()
                .filter(b -> b.sourcePath() != null && belongsToModule(rootPath, b.sourcePath(), moduleName))
                .toList();

        List<DependencyEdge> depGraph = result.dependencyGraph().stream()
                .filter(de -> beans.stream().anyMatch(b -> b.id().equals(de.fromBean())))
                .toList();

        ProjectSummary summary = new ProjectSummary(
                moduleName,
                result.summary().rootPath(),
                result.summary().buildTool(),
                result.summary().javaVersion(),
                result.summary().springBootVersion(),
                1,
                beans.size(),
                beans.size(),
                endpoints.size(),
                kafkaListeners.size(),
                scheduledJobs.size(),
                (int) beans.stream().filter(b -> "Repository".equals(b.beanType())).count(),
                properties.size()
        );

        return new AnalysisResult(
                summary, beans, endpoints, kafkaListeners, scheduledJobs,
                properties, propertyRefs, circularDeps, unusedBeans,
                entities, dtos, result.dtoEntityMappings(), externalCalls,
                serviceDeps, depGraph
        );
    }

    private boolean belongsToModule(Path rootPath, Path sourcePath, String moduleName) {
        try {
            Path relative = rootPath.relativize(sourcePath.toAbsolutePath().normalize());
            return relative.getNameCount() > 1 && relative.getName(0).toString().equals(moduleName);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean belongsToModuleByOwner(Path rootPath, String owner, String moduleName, AnalysisResult result) {
        // Try to find the bean by owner class name and check its source path
        return result.beans().stream()
                .filter(b -> owner != null && (owner.contains(b.className()) || b.id().equals(owner)))
                .anyMatch(b -> b.sourcePath() != null && belongsToModule(rootPath, b.sourcePath(), moduleName));
    }

    public record ModuleInfo(
            String name,
            int beanCount,
            int endpointCount,
            int entityCount,
            int dtoCount
    ) {}
}
