package dev.anatomist.web;

import dev.anatomist.core.model.AnalysisResult;
import dev.anatomist.exporter.JsonAnalysisExporter;
import dev.anatomist.exporter.OpenApiExporter;
import dev.anatomist.spring.SpringProjectAnalyzer;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Path;

@RestController
@RequestMapping("/api/projects")
public class AnalysisApiController {
    private final SpringProjectAnalyzer analyzer;
    private final AnalysisState state;
    private final JsonAnalysisExporter exporter;
    private final OpenApiExporter openApiExporter;

    public AnalysisApiController(SpringProjectAnalyzer analyzer, AnalysisState state, JsonAnalysisExporter exporter, OpenApiExporter openApiExporter) {
        this.analyzer = analyzer;
        this.state = state;
        this.exporter = exporter;
        this.openApiExporter = openApiExporter;
    }

    @PostMapping("/analyze")
    public StoredAnalysis analyze(@Valid @RequestBody AnalyzeRequest request) {
        AnalysisResult result = analyzer.analyze(Path.of(request.path()));
        return state.save(result);
    }

    @GetMapping("/current")
    public AnalysisResult current() {
        return state.currentResult();
    }

    @GetMapping("/{projectId}/summary")
    public Object summary(@PathVariable("projectId") String projectId) {
        return state.currentResult().summary();
    }

    @GetMapping("/{projectId}/beans")
    public Object beans(@PathVariable("projectId") String projectId) {
        return state.currentResult().beans();
    }

    @GetMapping("/{projectId}/endpoints")
    public Object endpoints(@PathVariable("projectId") String projectId) {
        return state.currentResult().endpoints();
    }

    @GetMapping("/{projectId}/kafka")
    public Object kafka(@PathVariable("projectId") String projectId) {
        return state.currentResult().kafkaListeners();
    }

    @GetMapping("/{projectId}/jobs")
    public Object jobs(@PathVariable("projectId") String projectId) {
        return state.currentResult().scheduledJobs();
    }

    @GetMapping("/{projectId}/properties")
    public Object properties(@PathVariable("projectId") String projectId) {
        return state.currentResult().properties();
    }

    @GetMapping("/{projectId}/graph")
    public Object graph(@PathVariable("projectId") String projectId) {
        return state.currentResult().dependencyGraph();
    }

    @GetMapping("/{projectId}/service-graph")
    public Object serviceGraph(@PathVariable("projectId") String projectId) {
        return state.currentResult().serviceDependencies();
    }

    @GetMapping("/{projectId}/external-calls")
    public Object externalCalls(@PathVariable("projectId") String projectId) {
        return state.currentResult().externalServiceCalls();
    }

    @GetMapping(value = "/{projectId}/export/json", produces = MediaType.APPLICATION_JSON_VALUE)
    public String exportJson(@PathVariable("projectId") String projectId) {
        return exporter.export(state.currentResult());
    }

    @GetMapping(value = "/{projectId}/export/openapi.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public String exportOpenApiJson(@PathVariable("projectId") String projectId) {
        return openApiExporter.exportJson(state.currentResult());
    }

    @GetMapping(value = "/{projectId}/export/openapi.yaml", produces = "application/yaml")
    public String exportOpenApiYaml(@PathVariable("projectId") String projectId) {
        return openApiExporter.exportYaml(state.currentResult());
    }
}
