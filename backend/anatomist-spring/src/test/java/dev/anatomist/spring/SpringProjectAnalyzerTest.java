package dev.anatomist.spring;

import dev.anatomist.core.model.AnalysisResult;
import dev.anatomist.core.model.PropertyModel;
import dev.anatomist.core.model.PropertyReferenceModel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpringProjectAnalyzerTest {
    private final SpringProjectAnalyzer analyzer = new SpringProjectAnalyzer();

    @Test
    void mapsPropertyUsageAndMissingReferences(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("pom.xml"), """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>dev.anatomist</groupId>
                    <artifactId>sample</artifactId>
                    <version>1.0.0</version>
                    <properties>
                        <java.version>21</java.version>
                        <spring-boot.version>3.5.0</spring-boot.version>
                    </properties>
                </project>
                """);

        Path javaRoot = tempDir.resolve("src/main/java/dev/demo");
        Files.createDirectories(javaRoot);
        Files.writeString(javaRoot.resolve("DemoService.java"), """
                package dev.demo;

                import org.springframework.beans.factory.annotation.Value;
                import org.springframework.boot.context.properties.ConfigurationProperties;
                import org.springframework.stereotype.Service;

                @Service
                @ConfigurationProperties(prefix = "demo")
                public class DemoService {
                    @Value("${demo.name}")
                    private String demoName;

                    @Value("${missing.key}")
                    private String missingValue;
                }
                """);

        Path resourcesRoot = tempDir.resolve("src/main/resources");
        Files.createDirectories(resourcesRoot);
        Files.writeString(resourcesRoot.resolve("application.yml"), """
                demo:
                  name: Spring Anatomist
                  enabled: true
                """);

        AnalysisResult result = analyzer.analyze(tempDir);

        PropertyModel nameProperty = result.properties().stream()
                .filter(property -> property.key().equals("demo.name"))
                .findFirst()
                .orElseThrow();
        PropertyModel enabledProperty = result.properties().stream()
                .filter(property -> property.key().equals("demo.enabled"))
                .findFirst()
                .orElseThrow();

        assertTrue(nameProperty.usedBy().stream().anyMatch(owner -> owner.contains("DemoService#demoName")));
        assertTrue(enabledProperty.usedBy().stream().anyMatch(owner -> owner.contains("DemoService")));

        PropertyReferenceModel missingReference = result.propertyReferences().stream()
                .filter(reference -> reference.key().equals("missing.key"))
                .findFirst()
                .orElseThrow();
        assertFalse(missingReference.resolved());
        assertEquals("value", missingReference.referenceType());
    }

    @Test
    void detectsCircularDependencies(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("pom.xml"), """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>dev.anatomist</groupId>
                    <artifactId>sample</artifactId>
                    <version>1.0.0</version>
                </project>
                """);

        Path javaRoot = tempDir.resolve("src/main/java/dev/cycle");
        Files.createDirectories(javaRoot);
        Files.writeString(javaRoot.resolve("AlphaService.java"), """
                package dev.cycle;

                import org.springframework.stereotype.Service;

                @Service
                public class AlphaService {
                    private final BetaService betaService;

                    public AlphaService(BetaService betaService) {
                        this.betaService = betaService;
                    }
                }
                """);
        Files.writeString(javaRoot.resolve("BetaService.java"), """
                package dev.cycle;

                import org.springframework.stereotype.Service;

                @Service
                public class BetaService {
                    private final AlphaService alphaService;

                    public BetaService(AlphaService alphaService) {
                        this.alphaService = alphaService;
                    }
                }
                """);

        AnalysisResult result = analyzer.analyze(tempDir);

        assertFalse(result.circularDependencies().isEmpty());
        assertTrue(result.circularDependencies().stream()
                .anyMatch(cycle -> cycle.beanPath().toString().contains("AlphaService")
                        && cycle.beanPath().toString().contains("BetaService")));
    }

    @Test
    void detectsUnusedBeans(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("pom.xml"), """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>dev.anatomist</groupId>
                    <artifactId>sample</artifactId>
                    <version>1.0.0</version>
                </project>
                """);

        Path javaRoot = tempDir.resolve("src/main/java/dev/unused");
        Files.createDirectories(javaRoot);
        Files.writeString(javaRoot.resolve("HealthController.java"), """
                package dev.unused;

                import org.springframework.web.bind.annotation.GetMapping;
                import org.springframework.web.bind.annotation.RestController;

                @RestController
                public class HealthController {
                    private final UsedService usedService;

                    public HealthController(UsedService usedService) {
                        this.usedService = usedService;
                    }

                    @GetMapping("/health")
                    public String health() {
                        return usedService.value();
                    }
                }
                """);
        Files.writeString(javaRoot.resolve("UsedService.java"), """
                package dev.unused;

                import org.springframework.stereotype.Service;

                @Service
                public class UsedService {
                    private final SupportService supportService;

                    public UsedService(SupportService supportService) {
                        this.supportService = supportService;
                    }

                    public String value() {
                        return supportService.value();
                    }
                }
                """);
        Files.writeString(javaRoot.resolve("SupportService.java"), """
                package dev.unused;

                import org.springframework.stereotype.Service;

                @Service
                public class SupportService {
                    public String value() {
                        return "ok";
                    }
                }
                """);
        Files.writeString(javaRoot.resolve("LonelyService.java"), """
                package dev.unused;

                import org.springframework.stereotype.Service;

                @Service
                public class LonelyService {
                }
                """);

        AnalysisResult result = analyzer.analyze(tempDir);

        assertTrue(result.unusedBeans().stream().anyMatch(bean -> bean.className().equals("LonelyService")));
        assertFalse(result.unusedBeans().stream().anyMatch(bean -> bean.className().equals("UsedService")));
        assertTrue(result.serviceDependencies().stream()
                .anyMatch(edge -> edge.fromService().endsWith("UsedService") && edge.toService().endsWith("SupportService")));
    }

    @Test
    void extractsEntitiesAndRelations(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("pom.xml"), """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>dev.anatomist</groupId>
                    <artifactId>sample</artifactId>
                    <version>1.0.0</version>
                </project>
                """);

        Path javaRoot = tempDir.resolve("src/main/java/dev/domain");
        Files.createDirectories(javaRoot);
        Files.writeString(javaRoot.resolve("OrderEntity.java"), """
                package dev.domain;

                import jakarta.persistence.Column;
                import jakarta.persistence.Entity;
                import jakarta.persistence.Id;
                import jakarta.persistence.ManyToOne;
                import jakarta.persistence.Table;

                @Entity
                @Table(name = "orders")
                public class OrderEntity {
                    @Id
                    private Long id;

                    @Column(name = "order_number", nullable = false)
                    private String orderNumber;

                    @ManyToOne
                    private Customer customer;
                }
                """);
        Files.writeString(javaRoot.resolve("Customer.java"), """
                package dev.domain;

                import jakarta.persistence.Entity;
                import jakarta.persistence.Id;
                import jakarta.persistence.OneToMany;

                import java.util.List;

                @Entity
                public class Customer {
                    @Id
                    private Long id;

                    @OneToMany(mappedBy = "customer")
                    private List<OrderEntity> orders;
                }
                """);
        Files.writeString(javaRoot.resolve("OrderRepository.java"), """
                package dev.domain;

                import org.springframework.data.jpa.repository.JpaRepository;
                import org.springframework.stereotype.Repository;

                @Repository
                public interface OrderRepository extends JpaRepository<OrderEntity, Long> {
                }
                """);

        AnalysisResult result = analyzer.analyze(tempDir);

        assertEquals(2, result.entities().size());
        assertTrue(result.entities().stream().anyMatch(entity -> entity.className().equals("OrderEntity") && entity.tableName().equals("orders")));
        assertTrue(result.entities().stream()
                .filter(entity -> entity.className().equals("OrderEntity"))
                .flatMap(entity -> entity.relations().stream())
                .anyMatch(relation -> relation.targetEntity().endsWith("Customer") && relation.relationType().equals("ManyToOne")));
        assertTrue(result.entities().stream()
                .filter(entity -> entity.className().equals("OrderEntity"))
                .flatMap(entity -> entity.repositories().stream())
                .anyMatch(repository -> repository.equals("OrderRepository")));
    }

    @Test
    void exposesDtoTypesForEndpointsAndKafka(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("pom.xml"), """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>dev.anatomist</groupId>
                    <artifactId>sample</artifactId>
                    <version>1.0.0</version>
                </project>
                """);

        Path javaRoot = tempDir.resolve("src/main/java/dev/dto");
        Files.createDirectories(javaRoot);
        Files.writeString(javaRoot.resolve("OrderController.java"), """
                package dev.dto;

                import org.springframework.http.ResponseEntity;
                import org.springframework.web.bind.annotation.PostMapping;
                import org.springframework.web.bind.annotation.RequestBody;
                import org.springframework.web.bind.annotation.RestController;

                @RestController
                public class OrderController {
                    @PostMapping("/orders")
                    public ResponseEntity<OrderResponseDto> create(@RequestBody CreateOrderRequest request) {
                        OrderEntity entity = new OrderEntity();
                        return null;
                    }
                }
                """);
        Files.writeString(javaRoot.resolve("OrderEvents.java"), """
                package dev.dto;

                import org.springframework.kafka.annotation.KafkaListener;
                import org.springframework.stereotype.Component;

                @Component
                public class OrderEvents {
                    @KafkaListener(topics = "orders")
                    public void consume(OrderCreatedEvent event) {
                        OrderEntity entity = new OrderEntity();
                    }
                }
                """);
        Files.writeString(javaRoot.resolve("OrderEntity.java"), """
                package dev.dto;
                import jakarta.persistence.Entity;
                @Entity
                public class OrderEntity {
                }
                """);
        Files.writeString(javaRoot.resolve("CreateOrderRequest.java"), "package dev.dto; public record CreateOrderRequest(String id) {}");
        Files.writeString(javaRoot.resolve("OrderResponseDto.java"), "package dev.dto; public record OrderResponseDto(String id) {}");
        Files.writeString(javaRoot.resolve("OrderCreatedEvent.java"), "package dev.dto; public record OrderCreatedEvent(String id) {}");
        Files.writeString(javaRoot.resolve("OrderMapper.java"), """
                package dev.dto;

                import org.mapstruct.Mapper;

                @Mapper
                public interface OrderMapper {
                    OrderEntity toEntity(CreateOrderRequest request);
                    OrderResponseDto toDto(OrderEntity entity);
                }
                """);

        AnalysisResult result = analyzer.analyze(tempDir);

        assertTrue(result.endpoints().stream().anyMatch(endpoint ->
                endpoint.requestBodyType().equals("CreateOrderRequest")
                        && endpoint.responseType().equals("OrderResponseDto")));
        assertTrue(result.kafkaListeners().stream().anyMatch(listener ->
                listener.messageType().equals("OrderCreatedEvent")));
        assertTrue(result.dtos().stream().anyMatch(dto ->
                dto.className().equals("CreateOrderRequest")
                        && dto.fields().stream().anyMatch(field -> field.name().equals("id"))));
        assertTrue(result.dtos().stream().anyMatch(dto ->
                dto.className().equals("OrderCreatedEvent")
                        && dto.usages().stream().anyMatch(usage -> usage.channel().equals("Kafka"))));
        assertTrue(result.dtoEntityMappings().stream().anyMatch(mapping ->
                mapping.fromType().equals("CreateOrderRequest")
                        && mapping.toType().equals("OrderEntity")
                        && mapping.channel().equals("HTTP")));
        assertTrue(result.dtoEntityMappings().stream().anyMatch(mapping ->
                mapping.fromType().equals("OrderCreatedEvent")
                        && mapping.toType().equals("OrderEntity")
                        && mapping.channel().equals("Kafka")));
        assertTrue(result.dtoEntityMappings().stream().anyMatch(mapping ->
                mapping.fromType().equals("CreateOrderRequest")
                        && mapping.toType().equals("OrderEntity")
                        && mapping.channel().equals("Mapper")
                        && mapping.owner().equals("OrderMapper#toEntity")));
        assertTrue(result.dtoEntityMappings().stream().anyMatch(mapping ->
                mapping.fromType().equals("OrderEntity")
                        && mapping.toType().equals("OrderResponseDto")
                        && mapping.channel().equals("Mapper")
                        && mapping.owner().equals("OrderMapper#toDto")));
    }

    @Test
    void extractsExternalServiceCallsFromFeignRestTemplateAndWebClient(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("pom.xml"), """
                <project>
                    <modelVersion>4.0.0</modelVersion>
                    <groupId>dev.anatomist</groupId>
                    <artifactId>sample</artifactId>
                    <version>1.0.0</version>
                </project>
                """);

        Path javaRoot = tempDir.resolve("src/main/java/dev/integration");
        Files.createDirectories(javaRoot);
        Files.writeString(javaRoot.resolve("InventoryClient.java"), """
                package dev.integration;

                import org.springframework.cloud.openfeign.FeignClient;
                import org.springframework.web.bind.annotation.GetMapping;

                @FeignClient(name = "inventory-service", path = "/inventory")
                public interface InventoryClient {
                    @GetMapping("/items/{sku}")
                    String fetchItem();
                }
                """);
        Files.writeString(javaRoot.resolve("SyncService.java"), """
                package dev.integration;

                import org.springframework.stereotype.Service;
                import org.springframework.web.client.RestTemplate;
                import org.springframework.web.reactive.function.client.WebClient;

                @Service
                public class SyncService {
                    private final InventoryClient inventoryClient;
                    private final RestTemplate restTemplate;
                    private final WebClient webClient;

                    public SyncService(InventoryClient inventoryClient, RestTemplate restTemplate, WebClient webClient) {
                        this.inventoryClient = inventoryClient;
                        this.restTemplate = restTemplate;
                        this.webClient = webClient;
                    }

                    public void sync() {
                        inventoryClient.fetchItem();
                        restTemplate.getForObject("http://billing-service/api/invoices/42", String.class);
                        webClient.post().uri("http://shipping-service/api/shipments").retrieve().bodyToMono(String.class);
                    }
                }
                """);

        AnalysisResult result = analyzer.analyze(tempDir);

        assertEquals(3, result.externalServiceCalls().size());
        assertTrue(result.externalServiceCalls().stream().anyMatch(call ->
                call.clientType().equals("Feign")
                        && call.targetService().equals("inventory-service")
                        && call.httpMethod().equals("GET")
                        && call.endpoint().equals("/inventory/items/{sku}")
                        && call.owner().equals("SyncService#sync")));
        assertTrue(result.externalServiceCalls().stream().anyMatch(call ->
                call.clientType().equals("RestTemplate")
                        && call.targetService().equals("billing-service")
                        && call.httpMethod().equals("GET")
                        && call.endpoint().equals("http://billing-service/api/invoices/42")));
        assertTrue(result.externalServiceCalls().stream().anyMatch(call ->
                call.clientType().equals("WebClient")
                        && call.targetService().equals("shipping-service")
                        && call.httpMethod().equals("POST")
                        && call.endpoint().equals("http://shipping-service/api/shipments")));
    }
}
