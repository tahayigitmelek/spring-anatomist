package dev.anatomist.core.model;

import java.nio.file.Path;
import java.util.List;

public record BeanModel(
        String id,
        String name,
        String className,
        String packageName,
        Path sourcePath,
        String beanType,
        List<String> annotations,
        List<DependencyModel> dependencies,
        List<String> profiles,
        String scope,
        List<String> conditionalAnnotations
) {
}
