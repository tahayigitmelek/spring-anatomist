package dev.anatomist.exporter;

import dev.anatomist.core.model.AnalysisResult;
import dev.anatomist.core.model.DependencyEdge;
import dev.anatomist.core.model.EndpointModel;
import dev.anatomist.core.model.ProjectSummary;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenApiExporterTest {
    private final OpenApiExporter exporter = new OpenApiExporter();

    @Test
    void exportsOpenApiJsonAndYaml() {
        AnalysisResult result = new AnalysisResult(
                new ProjectSummary("demo-app", null, "Maven", "21", "3.5.0", 1, 1, 0, 1, 0, 0, 0, 0),
                List.of(),
                List.of(new EndpointModel(
                        "DemoController#getDemo",
                        "GET",
                        "/api/demo",
                        "DemoController",
                        "getDemo",
                        "",
                        "String",
                        List.of("String id"),
                        List.of("PreAuthorize"),
                        null
                )),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.<DependencyEdge>of()
        );

        String json = exporter.exportJson(result);
        String yaml = exporter.exportYaml(result);

        assertTrue(json.contains("\"openapi\" : \"3.0.3\""));
        assertTrue(json.contains("\"/api/demo\""));
        assertTrue(yaml.contains("openapi: 3.0.3"));
        assertTrue(yaml.contains("/api/demo:"));
        assertTrue(yaml.contains("x-security-annotations"));
    }
}
