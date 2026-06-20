package dev.anatomist.spring;

import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.expr.Expression;
import com.github.javaparser.ast.expr.MethodCallExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.ObjectCreationExpr;
import com.github.javaparser.ast.body.VariableDeclarator;
import dev.anatomist.core.model.AnalysisResult;
import dev.anatomist.core.model.BeanModel;
import dev.anatomist.core.model.CircularDependencyModel;
import dev.anatomist.core.model.DependencyEdge;
import dev.anatomist.core.model.DependencyModel;
import dev.anatomist.core.model.DtoFieldModel;
import dev.anatomist.core.model.DtoEntityMappingModel;
import dev.anatomist.core.model.DtoModel;
import dev.anatomist.core.model.DtoUsageModel;
import dev.anatomist.core.model.EntityFieldModel;
import dev.anatomist.core.model.EntityModel;
import dev.anatomist.core.model.EntityRelationModel;
import dev.anatomist.core.model.EndpointModel;
import dev.anatomist.core.model.ExternalServiceCallModel;
import dev.anatomist.core.model.KafkaListenerModel;
import dev.anatomist.core.model.PropertyReferenceModel;
import dev.anatomist.core.model.ProjectSummary;
import dev.anatomist.core.model.PropertyModel;
import dev.anatomist.core.model.ScheduledJobModel;
import dev.anatomist.core.model.ServiceDependencyModel;
import dev.anatomist.parser.JavaSourceParser;
import dev.anatomist.parser.ProjectScan;
import dev.anatomist.parser.ProjectScanner;
import dev.anatomist.parser.SourceFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SpringProjectAnalyzer {
    private static final List<String> BEAN_ANNOTATIONS = List.of(
            "Component", "Service", "Repository", "Controller", "RestController", "Configuration", "SpringBootApplication"
    );
    private static final List<String> MAPPING_ANNOTATIONS = List.of(
            "RequestMapping", "GetMapping", "PostMapping", "PutMapping", "PatchMapping", "DeleteMapping"
    );
    private static final List<String> HTTP_METHOD_NAMES = List.of("get", "post", "put", "delete", "patch");
    private static final List<String> SECURITY_ANNOTATIONS = List.of("PreAuthorize", "PostAuthorize", "Secured", "RolesAllowed");
    private static final List<String> ENTITY_ANNOTATIONS = List.of("Entity", "MappedSuperclass");
    private static final List<String> RELATION_ANNOTATIONS = List.of("OneToOne", "OneToMany", "ManyToOne", "ManyToMany");
    private static final List<String> MAPPER_ANNOTATIONS = List.of("Mapper");
    private static final List<String> FEIGN_ANNOTATIONS = List.of("FeignClient");
    private static final Pattern PROPERTY_PLACEHOLDER = Pattern.compile("\\$\\{([^}:]+)(?::[^}]*)?}");
    private static final Pattern SPRING_BOOT_VERSION = Pattern.compile("<spring-boot.version>([^<]+)</spring-boot.version>|spring-boot-starter-parent[\\s\\S]*?<version>([^<]+)</version>");
    private static final Pattern JAVA_VERSION = Pattern.compile("<java.version>([^<]+)</java.version>|<maven.compiler.release>([^<]+)</maven.compiler.release>");

    private final ProjectScanner projectScanner = new ProjectScanner();
    private final JavaSourceParser javaSourceParser = new JavaSourceParser();
    private final ConfigurationAnalyzer configurationAnalyzer = new ConfigurationAnalyzer();

    public AnalysisResult analyze(Path rootPath) {
        ProjectScan scan = projectScanner.scan(rootPath);
        List<SourceFile> sourceFiles = javaSourceParser.parse(scan.javaFiles());

        List<BeanModel> beans = new ArrayList<>();
        List<EndpointModel> endpoints = new ArrayList<>();
        List<KafkaListenerModel> kafkaListeners = new ArrayList<>();
        List<ScheduledJobModel> scheduledJobs = new ArrayList<>();

        for (SourceFile sourceFile : sourceFiles) {
            sourceFile.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)
                    .forEach(type -> analyzeType(sourceFile, type, beans, endpoints, kafkaListeners, scheduledJobs));
        }

        List<PropertyModel> properties = configurationAnalyzer.analyze(scan.configurationFiles());
        List<PropertyReferenceModel> propertyReferences = extractPropertyReferences(sourceFiles, properties);
        List<PropertyModel> enrichedProperties = enrichProperties(properties, propertyReferences);
        List<DependencyEdge> dependencyGraph = beans.stream()
                .flatMap(bean -> bean.dependencies().stream().map(dependency -> new DependencyEdge(bean.id(), dependency.type(), dependency.injectionType())))
                .toList();
        List<CircularDependencyModel> circularDependencies = detectCircularDependencies(sourceFiles, beans);
        List<BeanModel> unusedBeans = detectUnusedBeans(sourceFiles, beans, endpoints, scheduledJobs, kafkaListeners);
        List<EntityModel> entities = extractEntities(sourceFiles, beans);
        List<DtoModel> dtos = extractDtos(sourceFiles, endpoints, kafkaListeners);
        List<DtoEntityMappingModel> dtoEntityMappings = extractDtoEntityMappings(sourceFiles, entities, dtos, endpoints, kafkaListeners);
        List<ExternalServiceCallModel> externalServiceCalls = extractExternalServiceCalls(sourceFiles, beans);
        List<ServiceDependencyModel> serviceDependencies = detectServiceDependencies(sourceFiles, beans);

        ProjectSummary summary = new ProjectSummary(
                scan.projectName(),
                scan.rootPath(),
                scan.buildTool(),
                detectJavaVersion(scan.rootPath()),
                detectSpringBootVersion(scan.rootPath()),
                scan.moduleCount(),
                scan.javaFiles().size(),
                beans.size(),
                endpoints.size(),
                kafkaListeners.size(),
                scheduledJobs.size(),
                (int) beans.stream().filter(bean -> bean.beanType().equals("Repository")).count(),
                enrichedProperties.size()
        );
        return new AnalysisResult(summary, beans, endpoints, kafkaListeners, scheduledJobs, enrichedProperties, propertyReferences, circularDependencies, unusedBeans, entities, dtos, dtoEntityMappings, externalServiceCalls, serviceDependencies, dependencyGraph);
    }

    private void analyzeType(
            SourceFile sourceFile,
            ClassOrInterfaceDeclaration type,
            List<BeanModel> beans,
            List<EndpointModel> endpoints,
            List<KafkaListenerModel> kafkaListeners,
            List<ScheduledJobModel> scheduledJobs
    ) {
        String packageName = sourceFile.compilationUnit().getPackageDeclaration().map(declaration -> declaration.getName().asString()).orElse("");
        boolean isBean = AnnotationSupport.findAny(type.getAnnotations(), BEAN_ANNOTATIONS).isPresent();
        boolean isController = AnnotationSupport.findAny(type.getAnnotations(), List.of("Controller", "RestController")).isPresent();

        if (isBean) {
            beans.add(extractBean(sourceFile, type, packageName));
        }

        String classPath = AnnotationSupport.find(type.getAnnotations(), "RequestMapping")
                .flatMap(annotation -> AnnotationSupport.value(annotation, "value").or(() -> AnnotationSupport.value(annotation, "path")))
                .orElse("");

        for (MethodDeclaration method : type.getMethods()) {
            if (isController) {
                extractEndpoint(sourceFile, type, method, classPath).ifPresent(endpoints::add);
            }
            extractKafkaListener(sourceFile, type, method).ifPresent(kafkaListeners::add);
            extractScheduledJob(sourceFile, type, method).ifPresent(scheduledJobs::add);
        }
    }

    private BeanModel extractBean(SourceFile sourceFile, ClassOrInterfaceDeclaration type, String packageName) {
        String beanType = AnnotationSupport.findAny(type.getAnnotations(), BEAN_ANNOTATIONS)
                .map(AnnotationSupport::name)
                .orElse("Component");
        String className = type.getNameAsString();
        return new BeanModel(
                packageName + "." + className,
                lowerCamel(className),
                className,
                packageName,
                sourceFile.path(),
                beanType,
                AnnotationSupport.names(type.getAnnotations()),
                dependencies(type),
                annotationValues(type, "Profile"),
                annotationValues(type, "Scope").stream().findFirst().orElse("singleton"),
                type.getAnnotations().stream()
                        .map(AnnotationSupport::name)
                        .filter(name -> name.startsWith("Conditional"))
                        .toList()
        );
    }

    private List<DependencyModel> dependencies(ClassOrInterfaceDeclaration type) {
        List<DependencyModel> dependencies = new ArrayList<>();
        for (ConstructorDeclaration constructor : type.getConstructors()) {
            boolean autowired = AnnotationSupport.find(constructor.getAnnotations(), "Autowired").isPresent();
            if (type.getConstructors().size() == 1 || autowired) {
                constructor.getParameters().forEach(parameter -> dependencies.add(new DependencyModel(
                        parameter.getTypeAsString(),
                        parameter.getNameAsString(),
                        "constructor",
                        qualifier(parameter.getAnnotations()),
                        parameter.getTypeAsString().startsWith("Optional<")
                )));
            }
        }
        for (FieldDeclaration field : type.getFields()) {
            if (AnnotationSupport.findAny(field.getAnnotations(), List.of("Autowired", "Inject", "Resource")).isPresent()) {
                field.getVariables().forEach(variable -> dependencies.add(new DependencyModel(
                        variable.getTypeAsString(),
                        variable.getNameAsString(),
                        "field",
                        qualifier(field.getAnnotations()),
                        variable.getTypeAsString().startsWith("Optional<")
                )));
            }
        }
        if (AnnotationSupport.findAny(type.getAnnotations(), List.of("RequiredArgsConstructor", "AllArgsConstructor")).isPresent()) {
            type.getFields().stream()
                    .filter(field -> field.isFinal() || AnnotationSupport.find(field.getAnnotations(), "NonNull").isPresent())
                    .flatMap(field -> field.getVariables().stream())
                    .forEach(variable -> dependencies.add(new DependencyModel(variable.getTypeAsString(), variable.getNameAsString(), "lombok-constructor", "", false)));
        }
        return dependencies;
    }

    private Optional<EndpointModel> extractEndpoint(SourceFile sourceFile, ClassOrInterfaceDeclaration type, MethodDeclaration method, String classPath) {
        return AnnotationSupport.findAny(method.getAnnotations(), MAPPING_ANNOTATIONS).map(annotation -> {
            String annotationName = AnnotationSupport.name(annotation);
            String methodPath = AnnotationSupport.value(annotation, "value")
                    .or(() -> AnnotationSupport.value(annotation, "path"))
                    .orElse("");
            String httpMethod = switch (annotationName) {
                case "GetMapping" -> "GET";
                case "PostMapping" -> "POST";
                case "PutMapping" -> "PUT";
                case "PatchMapping" -> "PATCH";
                case "DeleteMapping" -> "DELETE";
                default -> AnnotationSupport.value(annotation, "method").orElse("ANY").replace("RequestMethod.", "");
            };
            String requestBodyType = method.getParameters().stream()
                    .filter(parameter -> AnnotationSupport.find(parameter.getAnnotations(), "RequestBody").isPresent())
                    .map(parameter -> simplifyTypeForDisplay(parameter.getType().asString()))
                    .findFirst()
                    .orElse("");
            return new EndpointModel(
                    type.getNameAsString() + "#" + method.getNameAsString(),
                    httpMethod,
                    joinPaths(classPath, methodPath),
                    type.getNameAsString(),
                    method.getNameAsString(),
                    requestBodyType,
                    simplifyTypeForDisplay(method.getTypeAsString()),
                    method.getParameters().stream().map(parameter -> parameter.getTypeAsString() + " " + parameter.getNameAsString()).toList(),
                    method.getAnnotations().stream().map(AnnotationSupport::name).filter(SECURITY_ANNOTATIONS::contains).toList(),
                    sourceFile.path()
            );
        });
    }

    private Optional<KafkaListenerModel> extractKafkaListener(SourceFile sourceFile, ClassOrInterfaceDeclaration type, MethodDeclaration method) {
        return AnnotationSupport.find(method.getAnnotations(), "KafkaListener").map(annotation -> new KafkaListenerModel(
                type.getNameAsString() + "#" + method.getNameAsString(),
                type.getNameAsString(),
                method.getNameAsString(),
                splitValues(AnnotationSupport.value(annotation, "topics").or(() -> AnnotationSupport.value(annotation, "value")).orElse("")),
                AnnotationSupport.value(annotation, "groupId").orElse(""),
                AnnotationSupport.value(annotation, "containerFactory").orElse(""),
                method.getParameters().stream().findFirst().map(parameter -> simplifyTypeForDisplay(parameter.getTypeAsString())).orElse(""),
                sourceFile.path()
        ));
    }

    private Optional<ScheduledJobModel> extractScheduledJob(SourceFile sourceFile, ClassOrInterfaceDeclaration type, MethodDeclaration method) {
        return AnnotationSupport.find(method.getAnnotations(), "Scheduled").map(annotation -> new ScheduledJobModel(
                type.getNameAsString() + "#" + method.getNameAsString(),
                type.getNameAsString(),
                method.getNameAsString(),
                AnnotationSupport.value(annotation, "cron").orElse(""),
                AnnotationSupport.value(annotation, "fixedRate").orElse(""),
                AnnotationSupport.value(annotation, "fixedDelay").orElse(""),
                AnnotationSupport.value(annotation, "initialDelay").orElse(""),
                annotationValues(type, "Profile").stream().findFirst().orElse(""),
                sourceFile.path()
        ));
    }

    private static List<String> annotationValues(ClassOrInterfaceDeclaration type, String annotationName) {
        return AnnotationSupport.find(type.getAnnotations(), annotationName)
                .flatMap(annotation -> AnnotationSupport.value(annotation, "value"))
                .map(SpringProjectAnalyzer::splitValues)
                .orElseGet(List::of);
    }

    private static String qualifier(com.github.javaparser.ast.NodeList<com.github.javaparser.ast.expr.AnnotationExpr> annotations) {
        return AnnotationSupport.find(annotations, "Qualifier")
                .flatMap(annotation -> AnnotationSupport.value(annotation, "value"))
                .orElse("");
    }

    private List<PropertyReferenceModel> extractPropertyReferences(List<SourceFile> sourceFiles, List<PropertyModel> properties) {
        List<PropertyReferenceModel> references = new ArrayList<>();
        for (SourceFile sourceFile : sourceFiles) {
            sourceFile.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)
                    .forEach(type -> collectPropertyReferences(sourceFile, type, references, properties));
        }
        return references;
    }

    private void collectPropertyReferences(
            SourceFile sourceFile,
            ClassOrInterfaceDeclaration type,
            List<PropertyReferenceModel> references,
            List<PropertyModel> properties
    ) {
        String className = qualifiedClassName(sourceFile, type);
        collectConfigurationPropertiesReference(type.getAnnotations(), className, sourceFile.path(), references, properties);

        for (FieldDeclaration field : type.getFields()) {
            String owner = className + "#" + field.getVariables().stream()
                    .findFirst()
                    .map(variable -> variable.getNameAsString())
                    .orElse("field");
            collectValueReference(field.getAnnotations(), owner, sourceFile.path(), references, properties);
        }

        for (ConstructorDeclaration constructor : type.getConstructors()) {
            for (Parameter parameter : constructor.getParameters()) {
                collectValueReference(parameter.getAnnotations(), className + "#constructor(" + parameter.getNameAsString() + ")", sourceFile.path(), references, properties);
            }
        }

        for (MethodDeclaration method : type.getMethods()) {
            String owner = className + "#" + method.getNameAsString();
            collectConfigurationPropertiesReference(method.getAnnotations(), owner, sourceFile.path(), references, properties);
            for (Parameter parameter : method.getParameters()) {
                collectValueReference(parameter.getAnnotations(), owner + "(" + parameter.getNameAsString() + ")", sourceFile.path(), references, properties);
            }
        }
    }

    private void collectValueReference(
            com.github.javaparser.ast.NodeList<AnnotationExpr> annotations,
            String owner,
            Path sourcePath,
            List<PropertyReferenceModel> references,
            List<PropertyModel> properties
    ) {
        AnnotationSupport.find(annotations, "Value")
                .flatMap(annotation -> AnnotationSupport.value(annotation, "value"))
                .ifPresent(rawValue -> extractPropertyKey(rawValue)
                        .ifPresent(key -> references.add(new PropertyReferenceModel(
                                key,
                                owner,
                                sourcePath,
                                "value",
                                properties.stream().anyMatch(property -> property.key().equals(key))
                        ))));
    }

    private void collectConfigurationPropertiesReference(
            com.github.javaparser.ast.NodeList<AnnotationExpr> annotations,
            String owner,
            Path sourcePath,
            List<PropertyReferenceModel> references,
            List<PropertyModel> properties
    ) {
        AnnotationSupport.find(annotations, "ConfigurationProperties")
                .flatMap(annotation -> AnnotationSupport.value(annotation, "prefix"))
                .ifPresent(prefix -> references.add(new PropertyReferenceModel(
                        prefix,
                        owner,
                        sourcePath,
                        "configuration-properties",
                        properties.stream().anyMatch(property -> property.key().equals(prefix) || property.key().startsWith(prefix + "."))
                )));
    }

    private List<PropertyModel> enrichProperties(List<PropertyModel> properties, List<PropertyReferenceModel> references) {
        Map<String, List<String>> usageMap = new LinkedHashMap<>();
        for (PropertyModel property : properties) {
            usageMap.put(property.key(), new ArrayList<>());
        }
        for (PropertyReferenceModel reference : references) {
            if ("value".equals(reference.referenceType())) {
                usageMap.computeIfAbsent(reference.key(), ignored -> new ArrayList<>()).add(reference.owner());
                continue;
            }
            for (PropertyModel property : properties) {
                if (property.key().equals(reference.key()) || property.key().startsWith(reference.key() + ".")) {
                    usageMap.computeIfAbsent(property.key(), ignored -> new ArrayList<>()).add(reference.owner());
                }
            }
        }
        return properties.stream()
                .map(property -> new PropertyModel(
                        property.key(),
                        property.value(),
                        property.sourceFile(),
                        property.profile(),
                        usageMap.getOrDefault(property.key(), List.of()).stream().distinct().sorted().toList(),
                        property.sensitive()
                ))
                .toList();
    }

    private Optional<String> extractPropertyKey(String rawValue) {
        Matcher matcher = PROPERTY_PLACEHOLDER.matcher(rawValue);
        if (!matcher.find()) {
            return Optional.empty();
        }
        return Optional.ofNullable(matcher.group(1));
    }

    private String qualifiedClassName(SourceFile sourceFile, ClassOrInterfaceDeclaration type) {
        String packageName = sourceFile.compilationUnit().getPackageDeclaration()
                .map(declaration -> declaration.getName().asString())
                .orElse("");
        return packageName.isBlank() ? type.getNameAsString() : packageName + "." + type.getNameAsString();
    }

    private List<CircularDependencyModel> detectCircularDependencies(List<SourceFile> sourceFiles, List<BeanModel> beans) {
        Map<String, BeanModel> beanById = beans.stream().collect(LinkedHashMap::new, (map, bean) -> map.put(bean.id(), bean), Map::putAll);
        Map<String, String> beanIdByType = beanTypeLookup(beans, sourceFiles);

        Map<String, List<String>> graph = new LinkedHashMap<>();
        for (BeanModel bean : beans) {
            List<String> dependencies = bean.dependencies().stream()
                    .map(dependency -> resolveDependencyBeanId(dependency, beanIdByType))
                    .flatMap(Optional::stream)
                    .filter(beanById::containsKey)
                    .toList();
            graph.put(bean.id(), dependencies);
        }

        Set<String> cycleKeys = new LinkedHashSet<>();
        List<CircularDependencyModel> cycles = new ArrayList<>();
        for (String beanId : graph.keySet()) {
            depthFirstDetect(beanId, graph, new ArrayList<>(), new LinkedHashSet<>(), cycleKeys, cycles);
        }
        return cycles;
    }

    private void depthFirstDetect(
            String current,
            Map<String, List<String>> graph,
            List<String> path,
            Set<String> pathSet,
            Set<String> cycleKeys,
            List<CircularDependencyModel> cycles
    ) {
        path.add(current);
        pathSet.add(current);

        for (String next : graph.getOrDefault(current, List.of())) {
            int existingIndex = path.indexOf(next);
            if (existingIndex >= 0) {
                List<String> cyclePath = new ArrayList<>(path.subList(existingIndex, path.size()));
                cyclePath.add(next);
                String cycleKey = canonicalCycleKey(cyclePath);
                if (cycleKeys.add(cycleKey)) {
                    cycles.add(new CircularDependencyModel(cyclePath));
                }
                continue;
            }
            if (!pathSet.contains(next)) {
                depthFirstDetect(next, graph, path, pathSet, cycleKeys, cycles);
            }
        }

        path.remove(path.size() - 1);
        pathSet.remove(current);
    }

    private Optional<String> resolveDependencyBeanId(DependencyModel dependency, Map<String, String> beanIdByType) {
        String normalizedType = dependency.type()
                .replace("Optional<", "")
                .replace(">", "")
                .trim();
        return Optional.ofNullable(beanIdByType.get(normalizedType));
    }

    private String canonicalCycleKey(List<String> cyclePath) {
        List<String> ring = cyclePath.subList(0, cyclePath.size() - 1);
        int startIndex = 0;
        for (int i = 1; i < ring.size(); i++) {
            if (ring.get(i).compareTo(ring.get(startIndex)) < 0) {
                startIndex = i;
            }
        }
        List<String> rotated = new ArrayList<>();
        for (int i = 0; i < ring.size(); i++) {
            rotated.add(ring.get((startIndex + i) % ring.size()));
        }
        rotated.add(rotated.get(0));
        return String.join("->", rotated);
    }

    private List<BeanModel> detectUnusedBeans(
            List<SourceFile> sourceFiles,
            List<BeanModel> beans,
            List<EndpointModel> endpoints,
            List<ScheduledJobModel> scheduledJobs,
            List<KafkaListenerModel> kafkaListeners
    ) {
        Map<String, String> beanIdByType = beanTypeLookup(beans, sourceFiles);
        Set<String> directlyReferenced = new LinkedHashSet<>();
        for (BeanModel bean : beans) {
            for (DependencyModel dependency : bean.dependencies()) {
                resolveDependencyBeanId(dependency, beanIdByType).ifPresent(directlyReferenced::add);
            }
        }

        Set<String> entryPointBeans = new LinkedHashSet<>();
        endpoints.stream().map(EndpointModel::controllerClass).forEach(className -> resolveBeanIdForClass(beanIdByType, className).ifPresent(entryPointBeans::add));
        scheduledJobs.stream().map(ScheduledJobModel::className).forEach(className -> resolveBeanIdForClass(beanIdByType, className).ifPresent(entryPointBeans::add));
        kafkaListeners.stream().map(KafkaListenerModel::className).forEach(className -> resolveBeanIdForClass(beanIdByType, className).ifPresent(entryPointBeans::add));

        return beans.stream()
                .filter(bean -> isCandidateForUnusedAnalysis(bean))
                .filter(bean -> !directlyReferenced.contains(bean.id()))
                .filter(bean -> !entryPointBeans.contains(bean.id()))
                .toList();
    }

    private Map<String, String> beanTypeLookup(List<BeanModel> beans, List<SourceFile> sourceFiles) {
        Map<String, String> beanIdByType = new LinkedHashMap<>();
        for (BeanModel bean : beans) {
            beanIdByType.put(bean.className(), bean.id());
            beanIdByType.put(bean.packageName() + "." + bean.className(), bean.id());
        }
        if (sourceFiles != null) {
            for (SourceFile sf : sourceFiles) {
                for (ClassOrInterfaceDeclaration type : sf.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)) {
                    if (type.isInterface()) continue;
                    String className = type.getNameAsString();
                    String pkg = sf.compilationUnit().getPackageDeclaration().map(pd -> pd.getNameAsString()).orElse("");
                    beans.stream()
                            .filter(b -> b.className().equals(className) && b.packageName().equals(pkg))
                            .findFirst()
                            .ifPresent(bean -> {
                                type.getImplementedTypes().forEach(implemented -> {
                                    beanIdByType.put(implemented.getNameAsString(), bean.id());
                                });
                            });
                }
            }
        }
        return beanIdByType;
    }

    private Optional<String> resolveBeanIdForClass(Map<String, String> beanIdByType, String className) {
        return Optional.ofNullable(beanIdByType.get(className));
    }

    private boolean isCandidateForUnusedAnalysis(BeanModel bean) {
        return switch (bean.beanType()) {
            case "Service", "Component", "Repository" -> true;
            default -> false;
        };
    }

    private List<EntityModel> extractEntities(List<SourceFile> sourceFiles, List<BeanModel> beans) {
        Map<String, List<String>> repositoriesByEntity = detectRepositoryBindings(sourceFiles, beans);
        List<EntityModel> entities = new ArrayList<>();

        for (SourceFile sourceFile : sourceFiles) {
            for (ClassOrInterfaceDeclaration type : sourceFile.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)) {
                if (AnnotationSupport.findAny(type.getAnnotations(), ENTITY_ANNOTATIONS).isEmpty()) {
                    continue;
                }

                String packageName = sourceFile.compilationUnit().getPackageDeclaration()
                        .map(declaration -> declaration.getName().asString())
                        .orElse("");
                String className = type.getNameAsString();
                String entityId = packageName.isBlank() ? className : packageName + "." + className;
                String tableName = AnnotationSupport.find(type.getAnnotations(), "Table")
                        .flatMap(annotation -> AnnotationSupport.value(annotation, "name"))
                        .orElse(className);
                List<EntityFieldModel> fields = extractEntityFields(type);
                List<EntityRelationModel> relations = fields.stream()
                        .filter(field -> !field.relationType().isBlank() && !field.targetEntity().isBlank())
                        .map(field -> new EntityRelationModel(
                                entityId,
                                qualifyEntityName(packageName, field.targetEntity()),
                                field.relationType(),
                                field.name(),
                                relationMappedBy(type, field.name()).orElse("")
                        ))
                        .toList();

                entities.add(new EntityModel(
                        entityId,
                        className,
                        packageName,
                        tableName,
                        sourceFile.path(),
                        fields,
                        relations,
                        repositoriesByEntity.getOrDefault(className, List.of())
                ));
            }
        }

        return entities;
    }

    private List<DtoModel> extractDtos(List<SourceFile> sourceFiles, List<EndpointModel> endpoints, List<KafkaListenerModel> kafkaListeners) {
        Map<String, List<DtoUsageModel>> usagesByType = new LinkedHashMap<>();

        for (EndpointModel endpoint : endpoints) {
            if (!endpoint.requestBodyType().isBlank() && !isPrimitiveLike(endpoint.requestBodyType())) {
                usagesByType.computeIfAbsent(endpoint.requestBodyType(), ignored -> new ArrayList<>())
                        .add(new DtoUsageModel("HTTP", endpoint.controllerClass() + "#" + endpoint.methodName(), "request"));
            }
            if (!endpoint.responseType().isBlank() && !isPrimitiveLike(endpoint.responseType())) {
                usagesByType.computeIfAbsent(endpoint.responseType(), ignored -> new ArrayList<>())
                        .add(new DtoUsageModel("HTTP", endpoint.controllerClass() + "#" + endpoint.methodName(), "response"));
            }
        }

        for (KafkaListenerModel listener : kafkaListeners) {
            if (!listener.messageType().isBlank() && !isPrimitiveLike(listener.messageType())) {
                usagesByType.computeIfAbsent(listener.messageType(), ignored -> new ArrayList<>())
                        .add(new DtoUsageModel("Kafka", listener.className() + "#" + listener.methodName(), "payload"));
            }
        }

        List<DtoModel> dtos = new ArrayList<>();
        for (SourceFile sourceFile : sourceFiles) {
            String packageName = sourceFile.compilationUnit().getPackageDeclaration()
                    .map(declaration -> declaration.getName().asString())
                    .orElse("");

            sourceFile.compilationUnit().findAll(ClassOrInterfaceDeclaration.class).stream()
                    .filter(type -> usagesByType.containsKey(type.getNameAsString()))
                    .forEach(type -> dtos.add(new DtoModel(
                            qualifiedClassName(sourceFile, type),
                            type.getNameAsString(),
                            packageName,
                            sourceFile.path(),
                            extractDtoFields(type),
                            usagesByType.getOrDefault(type.getNameAsString(), List.of()).stream().distinct().toList()
                    )));

            sourceFile.compilationUnit().findAll(RecordDeclaration.class).stream()
                    .filter(record -> usagesByType.containsKey(record.getNameAsString()))
                    .forEach(record -> dtos.add(new DtoModel(
                            packageName.isBlank() ? record.getNameAsString() : packageName + "." + record.getNameAsString(),
                            record.getNameAsString(),
                            packageName,
                            sourceFile.path(),
                            record.getParameters().stream()
                                    .map(parameter -> new DtoFieldModel(parameter.getNameAsString(), simplifyTypeForDisplay(parameter.getTypeAsString())))
                                    .toList(),
                            usagesByType.getOrDefault(record.getNameAsString(), List.of()).stream().distinct().toList()
                    )));
        }

        return dtos.stream()
                .collect(LinkedHashMap<String, DtoModel>::new, (map, dto) -> map.putIfAbsent(dto.id(), dto), Map::putAll)
                .values()
                .stream()
                .sorted((left, right) -> left.className().compareToIgnoreCase(right.className()))
                .toList();
    }

    private List<DtoEntityMappingModel> extractDtoEntityMappings(
            List<SourceFile> sourceFiles,
            List<EntityModel> entities,
            List<DtoModel> dtos,
            List<EndpointModel> endpoints,
            List<KafkaListenerModel> kafkaListeners
    ) {
        Set<String> entityTypes = entities.stream().map(EntityModel::className).collect(LinkedHashSet::new, Set::add, Set::addAll);
        Set<String> dtoTypes = dtos.stream().map(DtoModel::className).collect(LinkedHashSet::new, Set::add, Set::addAll);
        Set<DtoEntityMappingModel> mappings = new LinkedHashSet<>();

        for (SourceFile sourceFile : sourceFiles) {
            for (ClassOrInterfaceDeclaration type : sourceFile.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)) {
                boolean mapperType = AnnotationSupport.findAny(type.getAnnotations(), MAPPER_ANNOTATIONS).isPresent()
                        || type.getNameAsString().endsWith("Mapper");
                for (MethodDeclaration method : type.getMethods()) {
                    Set<String> parameterTypes = method.getParameters().stream()
                            .map(parameter -> simplifyTypeForDisplay(parameter.getTypeAsString()))
                            .collect(LinkedHashSet::new, Set::add, Set::addAll);
                    Set<String> declaredTypes = method.findAll(VariableDeclarator.class).stream()
                            .map(variable -> simplifyTypeForDisplay(variable.getTypeAsString()))
                            .collect(LinkedHashSet::new, Set::add, Set::addAll);
                    Set<String> createdTypes = method.findAll(ObjectCreationExpr.class).stream()
                            .map(expr -> simplifyTypeForDisplay(expr.getTypeAsString()))
                            .collect(LinkedHashSet::new, Set::add, Set::addAll);
                    String returnType = simplifyTypeForDisplay(method.getTypeAsString());

                    Set<String> mentionedEntities = new LinkedHashSet<>();
                    Set<String> mentionedDtos = new LinkedHashSet<>();
                    parameterTypes.stream().filter(entityTypes::contains).forEach(mentionedEntities::add);
                    parameterTypes.stream().filter(dtoTypes::contains).forEach(mentionedDtos::add);
                    declaredTypes.stream().filter(entityTypes::contains).forEach(mentionedEntities::add);
                    declaredTypes.stream().filter(dtoTypes::contains).forEach(mentionedDtos::add);
                    createdTypes.stream().filter(entityTypes::contains).forEach(mentionedEntities::add);
                    createdTypes.stream().filter(dtoTypes::contains).forEach(mentionedDtos::add);
                    if (entityTypes.contains(returnType)) {
                        mentionedEntities.add(returnType);
                    }
                    if (dtoTypes.contains(returnType)) {
                        mentionedDtos.add(returnType);
                    }

                    if (mentionedDtos.isEmpty() || mentionedEntities.isEmpty()) {
                        mappings.addAll(inferSignatureMappings(method, mapperType, dtoTypes, entityTypes, type.getNameAsString(), endpoints, kafkaListeners));
                        continue;
                    }

                    String owner = type.getNameAsString() + "#" + method.getNameAsString();
                    String channel = determineChannel(owner, endpoints, kafkaListeners, mapperType);

                    Set<String> dtoInputs = parameterTypes.stream().filter(dtoTypes::contains).collect(LinkedHashSet::new, Set::add, Set::addAll);
                    Set<String> entityInputs = parameterTypes.stream().filter(entityTypes::contains).collect(LinkedHashSet::new, Set::add, Set::addAll);
                    Set<String> dtoOutputs = new LinkedHashSet<>();
                    Set<String> entityOutputs = new LinkedHashSet<>();
                    createdTypes.stream().filter(dtoTypes::contains).forEach(dtoOutputs::add);
                    createdTypes.stream().filter(entityTypes::contains).forEach(entityOutputs::add);
                    declaredTypes.stream().filter(dtoTypes::contains).forEach(dtoOutputs::add);
                    declaredTypes.stream().filter(entityTypes::contains).forEach(entityOutputs::add);
                    if (dtoTypes.contains(returnType)) {
                        dtoOutputs.add(returnType);
                    }
                    if (entityTypes.contains(returnType)) {
                        entityOutputs.add(returnType);
                    }

                    for (String dtoInput : dtoInputs) {
                        for (String entityOutput : entityOutputs.isEmpty() ? mentionedEntities : entityOutputs) {
                            mappings.add(new DtoEntityMappingModel(dtoInput, entityOutput, "dto-to-entity", owner, channel));
                        }
                    }
                    for (String entityInput : entityInputs) {
                        for (String dtoOutput : dtoOutputs.isEmpty() ? mentionedDtos : dtoOutputs) {
                            mappings.add(new DtoEntityMappingModel(entityInput, dtoOutput, "entity-to-dto", owner, channel));
                        }
                    }
                    if (dtoInputs.isEmpty() && entityInputs.isEmpty()) {
                        for (String dtoType : mentionedDtos) {
                            for (String entityType : mentionedEntities) {
                                mappings.add(new DtoEntityMappingModel(dtoType, entityType, "mixed", owner, channel));
                            }
                        }
                    }

                    mappings.addAll(inferSignatureMappings(method, mapperType, dtoTypes, entityTypes, type.getNameAsString(), endpoints, kafkaListeners));
                }
            }
        }

        return mappings.stream().toList();
    }

    private List<DtoEntityMappingModel> inferSignatureMappings(
            MethodDeclaration method,
            boolean mapperType,
            Set<String> dtoTypes,
            Set<String> entityTypes,
            String ownerType,
            List<EndpointModel> endpoints,
            List<KafkaListenerModel> kafkaListeners
    ) {
        if (method.getParameters().size() != 1) {
            return List.of();
        }

        String inputType = simplifyTypeForDisplay(method.getParameter(0).getTypeAsString());
        String outputType = simplifyTypeForDisplay(method.getTypeAsString());
        boolean dtoToEntity = dtoTypes.contains(inputType) && entityTypes.contains(outputType);
        boolean entityToDto = entityTypes.contains(inputType) && dtoTypes.contains(outputType);
        if (!dtoToEntity && !entityToDto) {
            return List.of();
        }

        String methodName = method.getNameAsString().toLowerCase(Locale.ROOT);
        boolean mapperLikeName = methodName.contains("todto")
                || methodName.contains("toentity")
                || methodName.contains("fromdto")
                || methodName.contains("fromentity")
                || methodName.startsWith("map");
        if (!mapperType && !mapperLikeName) {
            return List.of();
        }

        String owner = ownerType + "#" + method.getNameAsString();
        String channel = determineChannel(owner, endpoints, kafkaListeners, mapperType);
        if (dtoToEntity) {
            return List.of(new DtoEntityMappingModel(inputType, outputType, "dto-to-entity", owner, channel));
        }
        return List.of(new DtoEntityMappingModel(inputType, outputType, "entity-to-dto", owner, channel));
    }

    private List<DtoFieldModel> extractDtoFields(ClassOrInterfaceDeclaration type) {
        List<DtoFieldModel> fields = new ArrayList<>();
        for (FieldDeclaration field : type.getFields()) {
            field.getVariables().forEach(variable -> fields.add(new DtoFieldModel(
                    variable.getNameAsString(),
                    simplifyTypeForDisplay(variable.getTypeAsString())
            )));
        }
        return fields;
    }

    private List<ExternalServiceCallModel> extractExternalServiceCalls(List<SourceFile> sourceFiles, List<BeanModel> beans) {
        Map<String, String> beanIdsByType = beanTypeLookup(beans, sourceFiles);
        Map<String, FeignClientDescriptor> feignClients = detectFeignClients(sourceFiles);
        List<ExternalServiceCallModel> calls = new ArrayList<>();

        for (SourceFile sourceFile : sourceFiles) {
            for (ClassOrInterfaceDeclaration type : sourceFile.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)) {
                String sourceComponent = qualifiedClassName(sourceFile, type);
                if (!beanIdsByType.containsKey(type.getNameAsString()) && !beanIdsByType.containsKey(sourceComponent)) {
                    continue;
                }

                Map<String, String> fieldTypes = new LinkedHashMap<>();
                type.getFields().forEach(field -> field.getVariables().forEach(variable ->
                        fieldTypes.put(variable.getNameAsString(), simplifyTypeForDisplay(variable.getTypeAsString()))));

                for (MethodDeclaration method : type.getMethods()) {
                    calls.addAll(extractFeignCalls(sourceFile, type, method, sourceComponent, fieldTypes, feignClients));
                    calls.addAll(extractRestTemplateCalls(sourceFile, type, method, sourceComponent, fieldTypes));
                    calls.addAll(extractWebClientCalls(sourceFile, type, method, sourceComponent, fieldTypes));
                }
            }
        }

        return calls.stream().distinct().toList();
    }

    private Map<String, FeignClientDescriptor> detectFeignClients(List<SourceFile> sourceFiles) {
        Map<String, FeignClientDescriptor> clients = new LinkedHashMap<>();
        for (SourceFile sourceFile : sourceFiles) {
            for (ClassOrInterfaceDeclaration type : sourceFile.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)) {
                Optional<AnnotationExpr> annotation = AnnotationSupport.findAny(type.getAnnotations(), FEIGN_ANNOTATIONS);
                if (annotation.isEmpty()) {
                    continue;
                }
                String clientName = AnnotationSupport.value(annotation.get(), "name")
                        .or(() -> AnnotationSupport.value(annotation.get(), "value"))
                        .or(() -> AnnotationSupport.value(annotation.get(), "url"))
                        .orElse(type.getNameAsString());
                String baseUrl = AnnotationSupport.value(annotation.get(), "url").orElse(clientName);
                String basePath = AnnotationSupport.value(annotation.get(), "path").orElse("");
                Map<String, FeignMethodDescriptor> methods = new LinkedHashMap<>();
                for (MethodDeclaration method : type.getMethods()) {
                    AnnotationSupport.findAny(method.getAnnotations(), MAPPING_ANNOTATIONS).ifPresent(mapping -> {
                        String mappingName = AnnotationSupport.name(mapping);
                        String httpMethod = switch (mappingName) {
                            case "GetMapping" -> "GET";
                            case "PostMapping" -> "POST";
                            case "PutMapping" -> "PUT";
                            case "PatchMapping" -> "PATCH";
                            case "DeleteMapping" -> "DELETE";
                            default -> AnnotationSupport.value(mapping, "method").orElse("ANY").replace("RequestMethod.", "");
                        };
                        String path = AnnotationSupport.value(mapping, "value")
                                .or(() -> AnnotationSupport.value(mapping, "path"))
                                .orElse("");
                        methods.put(method.getNameAsString(), new FeignMethodDescriptor(httpMethod, joinPaths(basePath, path)));
                    });
                }
                FeignClientDescriptor descriptor = new FeignClientDescriptor(clientName, baseUrl, methods);
                clients.put(type.getNameAsString(), descriptor);
                clients.put(qualifiedClassName(sourceFile, type), descriptor);
            }
        }
        return clients;
    }

    private List<ExternalServiceCallModel> extractFeignCalls(
            SourceFile sourceFile,
            ClassOrInterfaceDeclaration type,
            MethodDeclaration method,
            String sourceComponent,
            Map<String, String> fieldTypes,
            Map<String, FeignClientDescriptor> feignClients
    ) {
        List<ExternalServiceCallModel> calls = new ArrayList<>();
        for (MethodCallExpr call : method.findAll(MethodCallExpr.class)) {
            String scopeName = call.getScope().filter(NameExpr.class::isInstance).map(Expression::toString).orElse("");
            if (scopeName.isBlank()) {
                continue;
            }
            String fieldType = fieldTypes.get(scopeName);
            if (fieldType == null || !feignClients.containsKey(fieldType)) {
                continue;
            }
            FeignClientDescriptor client = feignClients.get(fieldType);
            FeignMethodDescriptor descriptor = client.methods().getOrDefault(call.getNameAsString(), new FeignMethodDescriptor("ANY", ""));
            calls.add(new ExternalServiceCallModel(
                    sourceComponent,
                    type.getNameAsString() + "#" + method.getNameAsString(),
                    "Feign",
                    client.name(),
                    descriptor.httpMethod(),
                    descriptor.endpoint().isBlank() ? client.baseUrl() : descriptor.endpoint(),
                    sourceFile.path()
            ));
        }
        return calls;
    }

    private List<ExternalServiceCallModel> extractRestTemplateCalls(
            SourceFile sourceFile,
            ClassOrInterfaceDeclaration type,
            MethodDeclaration method,
            String sourceComponent,
            Map<String, String> fieldTypes
    ) {
        List<ExternalServiceCallModel> calls = new ArrayList<>();
        Map<String, String> methodTypes = collectMethodScopedTypes(method, fieldTypes);
        for (MethodCallExpr call : method.findAll(MethodCallExpr.class)) {
            String scopeName = call.getScope().filter(NameExpr.class::isInstance).map(Expression::toString).orElse("");
            if (scopeName.isBlank()) {
                continue;
            }
            String scopeType = methodTypes.get(scopeName);
            if (scopeType == null || !scopeType.endsWith("RestTemplate")) {
                continue;
            }
            String methodName = call.getNameAsString();
            if (!List.of("getForObject", "getForEntity", "postForObject", "postForEntity", "put", "delete", "exchange").contains(methodName)) {
                continue;
            }
            String endpoint = extractLiteralArgument(call, 0);
            String httpMethod = switch (methodName) {
                case "getForObject", "getForEntity" -> "GET";
                case "postForObject", "postForEntity" -> "POST";
                case "put" -> "PUT";
                case "delete" -> "DELETE";
                case "exchange" -> extractLiteralArgument(call, 1).replace("HttpMethod.", "");
                default -> "ANY";
            };
            calls.add(new ExternalServiceCallModel(
                    sourceComponent,
                    type.getNameAsString() + "#" + method.getNameAsString(),
                    "RestTemplate",
                    deriveTargetService(endpoint),
                    httpMethod,
                    endpoint,
                    sourceFile.path()
            ));
        }
        return calls;
    }

    private List<ExternalServiceCallModel> extractWebClientCalls(
            SourceFile sourceFile,
            ClassOrInterfaceDeclaration type,
            MethodDeclaration method,
            String sourceComponent,
            Map<String, String> fieldTypes
    ) {
        List<ExternalServiceCallModel> calls = new ArrayList<>();
        Map<String, String> methodTypes = collectMethodScopedTypes(method, fieldTypes);
        for (MethodCallExpr uriCall : method.findAll(MethodCallExpr.class)) {
            if (!uriCall.getNameAsString().equals("uri")) {
                continue;
            }
            String endpoint = extractLiteralArgument(uriCall, 0);
            if (endpoint.isBlank()) {
                continue;
            }
            String scopeText = uriCall.getScope().map(Expression::toString).orElse("");
            boolean webClientContext = methodTypes.entrySet().stream()
                    .filter(entry -> entry.getValue().contains("WebClient"))
                    .anyMatch(entry -> scopeText.contains(entry.getKey()));
            if (!webClientContext && !scopeText.contains("WebClient")) {
                continue;
            }
            String httpMethod = inferWebClientMethod(scopeText);
            calls.add(new ExternalServiceCallModel(
                    sourceComponent,
                    type.getNameAsString() + "#" + method.getNameAsString(),
                    "WebClient",
                    deriveTargetService(endpoint),
                    httpMethod,
                    endpoint,
                    sourceFile.path()
            ));
        }
        return calls;
    }

    private Map<String, String> collectMethodScopedTypes(MethodDeclaration method, Map<String, String> fieldTypes) {
        Map<String, String> types = new LinkedHashMap<>(fieldTypes);
        method.getParameters().forEach(parameter -> types.put(parameter.getNameAsString(), simplifyTypeForDisplay(parameter.getTypeAsString())));
        method.findAll(VariableDeclarator.class).forEach(variable -> types.put(variable.getNameAsString(), simplifyTypeForDisplay(variable.getTypeAsString())));
        return types;
    }

    private String extractLiteralArgument(MethodCallExpr call, int index) {
        if (call.getArguments().size() <= index) {
            return "";
        }
        return AnnotationSupport.clean(call.getArgument(index));
    }

    private String inferWebClientMethod(String scopeText) {
        String lowered = scopeText.toLowerCase(Locale.ROOT);
        for (String method : HTTP_METHOD_NAMES) {
            if (lowered.contains("." + method + "()")) {
                return method.toUpperCase(Locale.ROOT);
            }
        }
        return "ANY";
    }

    private String deriveTargetService(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) {
            return "unknown";
        }
        String normalized = endpoint.replace("\"", "");
        if (normalized.startsWith("http://") || normalized.startsWith("https://")) {
            String withoutProtocol = normalized.replaceFirst("^https?://", "");
            int slashIndex = withoutProtocol.indexOf('/');
            return slashIndex >= 0 ? withoutProtocol.substring(0, slashIndex) : withoutProtocol;
        }
        if (normalized.startsWith("${")) {
            return normalized;
        }
        return normalized.startsWith("/") ? "relative-path" : normalized;
    }

    private Map<String, List<String>> detectRepositoryBindings(List<SourceFile> sourceFiles, List<BeanModel> beans) {
        Set<String> repositoryTypes = beans.stream()
                .filter(bean -> "Repository".equals(bean.beanType()))
                .map(bean -> bean.packageName() + "." + bean.className())
                .collect(LinkedHashSet::new, Set::add, Set::addAll);
        Map<String, List<String>> repositoriesByEntity = new LinkedHashMap<>();

        for (SourceFile sourceFile : sourceFiles) {
            for (ClassOrInterfaceDeclaration type : sourceFile.compilationUnit().findAll(ClassOrInterfaceDeclaration.class)) {
                String qualifiedName = qualifiedClassName(sourceFile, type);
                if (!repositoryTypes.contains(qualifiedName)) {
                    continue;
                }

                type.getExtendedTypes().forEach(extendedType -> {
                    if (extendedType.getTypeArguments().isEmpty()) {
                        return;
                    }
                    List<com.github.javaparser.ast.type.Type> arguments = extendedType.getTypeArguments().orElseThrow().stream().toList();
                    if (arguments.isEmpty()) {
                        return;
                    }
                    String entityType = normalizeTypeName(arguments.get(0).asString());
                    repositoriesByEntity.computeIfAbsent(entityType, ignored -> new ArrayList<>()).add(type.getNameAsString());
                });
            }
        }

        repositoriesByEntity.replaceAll((entity, repositories) -> repositories.stream().distinct().sorted().toList());
        return repositoriesByEntity;
    }

    private List<EntityFieldModel> extractEntityFields(ClassOrInterfaceDeclaration type) {
        List<EntityFieldModel> fields = new ArrayList<>();
        for (FieldDeclaration field : type.getFields()) {
            String relationType = AnnotationSupport.findAny(field.getAnnotations(), RELATION_ANNOTATIONS)
                    .map(AnnotationSupport::name)
                    .orElse("");
            String targetEntity = field.getVariables().stream()
                    .findFirst()
                    .map(variable -> relationType.isBlank() ? "" : normalizeTypeName(variable.getTypeAsString()))
                    .orElse("");

            field.getVariables().forEach(variable -> fields.add(new EntityFieldModel(
                    variable.getNameAsString(),
                    variable.getTypeAsString(),
                    AnnotationSupport.find(field.getAnnotations(), "Column")
                            .flatMap(annotation -> AnnotationSupport.value(annotation, "name"))
                            .orElse(variable.getNameAsString()),
                    AnnotationSupport.find(field.getAnnotations(), "Id").isPresent(),
                    AnnotationSupport.find(field.getAnnotations(), "Column")
                            .flatMap(annotation -> AnnotationSupport.value(annotation, "nullable"))
                            .map(Boolean::parseBoolean)
                            .orElse(true),
                    relationType,
                    targetEntity
            )));
        }
        return fields;
    }

    private Optional<String> relationMappedBy(ClassOrInterfaceDeclaration type, String fieldName) {
        return type.getFields().stream()
                .filter(field -> field.getVariables().stream().anyMatch(variable -> variable.getNameAsString().equals(fieldName)))
                .findFirst()
                .flatMap(field -> AnnotationSupport.findAny(field.getAnnotations(), RELATION_ANNOTATIONS))
                .flatMap(annotation -> AnnotationSupport.value(annotation, "mappedBy"));
    }

    private List<ServiceDependencyModel> detectServiceDependencies(List<SourceFile> sourceFiles, List<BeanModel> beans) {
        Map<String, String> beanIdByType = beanTypeLookup(beans, sourceFiles);
        Map<String, BeanModel> beanById = beans.stream().collect(LinkedHashMap::new, (map, bean) -> map.put(bean.id(), bean), Map::putAll);

        return beans.stream()
                .filter(bean -> "Service".equals(bean.beanType()))
                .flatMap(bean -> bean.dependencies().stream()
                        .map(dependency -> toServiceDependency(bean, dependency, beanIdByType, beanById))
                        .flatMap(Optional::stream))
                .distinct()
                .toList();
    }

    private Optional<ServiceDependencyModel> toServiceDependency(
            BeanModel bean,
            DependencyModel dependency,
            Map<String, String> beanIdByType,
            Map<String, BeanModel> beanById
    ) {
        return resolveDependencyBeanId(dependency, beanIdByType)
                .map(beanById::get)
                .filter(target -> "Service".equals(target.beanType()))
                .map(target -> new ServiceDependencyModel(
                        bean.packageName() + "." + bean.className(),
                        target.packageName() + "." + target.className(),
                        dependency.injectionType()
                ));
    }

    private static List<String> splitValues(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return List.of(raw.split(",")).stream().map(String::trim).filter(value -> !value.isBlank()).toList();
    }

    private static String joinPaths(String classPath, String methodPath) {
        String joined = ("/" + nullToBlank(classPath) + "/" + nullToBlank(methodPath)).replaceAll("/+", "/");
        return joined.length() > 1 && joined.endsWith("/") ? joined.substring(0, joined.length() - 1) : joined;
    }

    private static String nullToBlank(String value) {
        return value == null ? "" : value;
    }

    private static String lowerCamel(String value) {
        if (value.isBlank()) {
            return value;
        }
        return value.substring(0, 1).toLowerCase(Locale.ROOT) + value.substring(1);
    }

    private static String normalizeTypeName(String rawType) {
        String normalized = rawType.replace("java.util.", "").trim();
        if (normalized.contains("<")) {
            normalized = normalized.substring(normalized.indexOf('<') + 1, normalized.lastIndexOf('>'));
        }
        if (normalized.contains(".")) {
            normalized = normalized.substring(normalized.lastIndexOf('.') + 1);
        }
        return normalized.replace(">", "").trim();
    }

    private static String qualifyEntityName(String packageName, String entityName) {
        if (entityName.contains(".") || packageName.isBlank()) {
            return entityName;
        }
        return packageName + "." + entityName;
    }

    private static boolean isPrimitiveLike(String typeName) {
        return List.of(
                "String", "Long", "Integer", "Boolean", "Double", "Float", "Short", "Byte", "Character",
                "void", "Void", "Object"
        ).contains(typeName) || typeName.matches("^[a-z]+$");
    }

    private String determineChannel(String owner, List<EndpointModel> endpoints, List<KafkaListenerModel> kafkaListeners, boolean mapperType) {
        if (endpoints.stream().anyMatch(endpoint -> (endpoint.controllerClass() + "#" + endpoint.methodName()).equals(owner))) {
            return "HTTP";
        }
        if (kafkaListeners.stream().anyMatch(listener -> (listener.className() + "#" + listener.methodName()).equals(owner))) {
            return "Kafka";
        }
        if (mapperType) {
            return "Mapper";
        }
        return "Code";
    }

    private static String simplifyTypeForDisplay(String rawType) {
        String simplified = rawType
                .replace("java.lang.", "")
                .replace("java.util.", "")
                .replace("org.springframework.http.", "")
                .replace("reactor.core.publisher.", "");

        List<String> wrappers = List.of("ResponseEntity<", "HttpEntity<", "Optional<", "Mono<", "Flux<", "CompletableFuture<");
        boolean unwrapped = true;
        while (unwrapped) {
            unwrapped = false;
            for (String wrapper : wrappers) {
                if (simplified.startsWith(wrapper) && simplified.endsWith(">")) {
                    simplified = simplified.substring(wrapper.length(), simplified.length() - 1).trim();
                    unwrapped = true;
                }
            }
        }
        return simplified;
    }

    private static String detectSpringBootVersion(Path rootPath) {
        return readPom(rootPath).map(content -> match(content, SPRING_BOOT_VERSION)).orElse("unknown");
    }

    private static String detectJavaVersion(Path rootPath) {
        return readPom(rootPath).map(content -> match(content, JAVA_VERSION)).orElse("unknown");
    }

    private static Optional<String> readPom(Path rootPath) {
        Path pom = rootPath.resolve("pom.xml");
        if (!Files.exists(pom)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(pom));
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    private static String match(String content, Pattern pattern) {
        Matcher matcher = pattern.matcher(content);
        if (!matcher.find()) {
            return "unknown";
        }
        for (int i = 1; i <= matcher.groupCount(); i++) {
            if (matcher.group(i) != null) {
                return matcher.group(i);
            }
        }
        return "unknown";
    }

    private record FeignClientDescriptor(String name, String baseUrl, Map<String, FeignMethodDescriptor> methods) {
    }

    private record FeignMethodDescriptor(String httpMethod, String endpoint) {
    }
}
