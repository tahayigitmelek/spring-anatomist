package dev.anatomist.exporter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import dev.anatomist.core.model.AnalysisResult;
import dev.anatomist.core.model.EndpointModel;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class OpenApiExporter {
    private final ObjectMapper objectMapper = new ObjectMapper()
            .findAndRegisterModules()
            .enable(SerializationFeature.INDENT_OUTPUT);

    public String exportJson(AnalysisResult result) {
        try {
            return objectMapper.writeValueAsString(document(result));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to export OpenAPI as JSON", exception);
        }
    }

    public String exportYaml(AnalysisResult result) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setPrettyFlow(true);
        options.setSplitLines(false);
        return new Yaml(options).dump(document(result));
    }

    private Map<String, Object> document(AnalysisResult result) {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("openapi", "3.0.3");
        root.put("info", info(result));
        root.put("paths", paths(result.endpoints()));
        return root;
    }

    private Map<String, Object> info(AnalysisResult result) {
        Map<String, Object> info = new LinkedHashMap<>();
        String title = result.summary().projectName() == null || result.summary().projectName().isBlank()
                ? "Spring Anatomist Export"
                : result.summary().projectName() + " API";
        info.put("title", title);
        info.put("version", "1.0.0");
        info.put("description", "Generated from static Spring endpoint analysis.");
        return info;
    }

    private Map<String, Object> paths(List<EndpointModel> endpoints) {
        Map<String, Object> paths = new LinkedHashMap<>();
        for (EndpointModel endpoint : endpoints) {
            Map<String, Object> pathItem = castMap(paths.computeIfAbsent(endpoint.path(), ignored -> new LinkedHashMap<>()));
            pathItem.put(endpoint.httpMethod().toLowerCase(), operation(endpoint));
        }
        return paths;
    }

    private Map<String, Object> operation(EndpointModel endpoint) {
        Map<String, Object> operation = new LinkedHashMap<>();
        operation.put("operationId", endpoint.controllerClass() + "_" + endpoint.methodName());
        operation.put("summary", endpoint.controllerClass() + "#" + endpoint.methodName());
        operation.put("tags", List.of(endpoint.controllerClass()));
        operation.put("responses", responses(endpoint));
        if (!endpoint.parameters().isEmpty()) {
            operation.put("parameters", endpoint.parameters().stream().map(this::parameter).toList());
        }
        if (!endpoint.requestBodyType().isBlank()) {
            operation.put("requestBody", requestBody(endpoint.requestBodyType()));
        }
        if (!endpoint.securityAnnotations().isEmpty()) {
            operation.put("x-security-annotations", endpoint.securityAnnotations());
        }
        return operation;
    }

    private Map<String, Object> responses(EndpointModel endpoint) {
        Map<String, Object> responses = new LinkedHashMap<>();
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("description", "Static analysis response for " + endpoint.responseType());
        if (!endpoint.responseType().isBlank() && !"void".equals(endpoint.responseType())) {
            response.put("content", Map.of(
                    "application/json", Map.of(
                            "schema", schemaRef(endpoint.responseType())
                    )
            ));
        }
        responses.put("200", response);
        return responses;
    }

    private Map<String, Object> requestBody(String requestBodyType) {
        return Map.of(
                "required", true,
                "content", Map.of(
                        "application/json", Map.of(
                                "schema", schemaRef(requestBodyType)
                        )
                )
        );
    }

    private Map<String, Object> parameter(String parameter) {
        String[] parts = parameter.split(" ", 2);
        String type = parts.length > 0 ? parts[0] : "Object";
        String name = parts.length > 1 ? parts[1] : "param";
        Map<String, Object> parameterModel = new LinkedHashMap<>();
        parameterModel.put("name", name);
        parameterModel.put("in", "query");
        parameterModel.put("required", false);
        parameterModel.put("schema", schemaRef(type));
        return parameterModel;
    }

    private Map<String, Object> schemaRef(String typeName) {
        return Map.of("type", primitiveType(typeName));
    }

    private String primitiveType(String typeName) {
        return switch (typeName) {
            case "int", "Integer", "long", "Long", "short", "Short" -> "integer";
            case "double", "Double", "float", "Float", "BigDecimal" -> "number";
            case "boolean", "Boolean" -> "boolean";
            case "List", "Set" -> "array";
            default -> "string";
        };
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        return (Map<String, Object>) value;
    }
}
