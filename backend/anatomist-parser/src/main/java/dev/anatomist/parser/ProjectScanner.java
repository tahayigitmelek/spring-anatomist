package dev.anatomist.parser;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class ProjectScanner {
    public ProjectScan scan(Path rootPath) {
        Path normalizedRoot = rootPath.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalizedRoot)) {
            throw new IllegalArgumentException("Project path is not a directory: " + normalizedRoot);
        }

        try (var paths = Files.walk(normalizedRoot)) {
            List<Path> allFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(path -> !isIgnored(path))
                    .toList();

            List<Path> javaFiles = allFiles.stream()
                    .filter(path -> path.toString().endsWith(".java"))
                    .toList();
            List<Path> configurationFiles = allFiles.stream()
                    .filter(ProjectScanner::isConfigurationFile)
                    .toList();

            return new ProjectScan(
                    normalizedRoot,
                    normalizedRoot.getFileName().toString(),
                    detectBuildTool(normalizedRoot),
                    countModules(allFiles),
                    javaFiles,
                    configurationFiles
            );
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to scan project: " + normalizedRoot, exception);
        }
    }

    private static String detectBuildTool(Path rootPath) {
        if (Files.exists(rootPath.resolve("pom.xml"))) {
            return "Maven";
        }
        if (Files.exists(rootPath.resolve("build.gradle")) || Files.exists(rootPath.resolve("build.gradle.kts"))) {
            return "Gradle";
        }
        return "unknown";
    }

    private static int countModules(List<Path> allFiles) {
        long mavenModules = allFiles.stream().filter(path -> path.getFileName().toString().equals("pom.xml")).count();
        long gradleModules = allFiles.stream()
                .filter(path -> path.getFileName().toString().equals("build.gradle") || path.getFileName().toString().equals("build.gradle.kts"))
                .count();
        return Math.max(1, (int) Math.max(mavenModules, gradleModules));
    }

    private static boolean isConfigurationFile(Path path) {
        String fileName = path.getFileName().toString();
        return fileName.equals("application.properties")
                || fileName.equals("bootstrap.properties")
                || fileName.startsWith("application-") && fileName.endsWith(".properties")
                || fileName.equals("application.yml")
                || fileName.equals("application.yaml")
                || fileName.equals("bootstrap.yml")
                || fileName.equals("bootstrap.yaml")
                || fileName.startsWith("application-") && (fileName.endsWith(".yml") || fileName.endsWith(".yaml"));
    }

    private static boolean isIgnored(Path path) {
        String normalized = path.toString();
        return normalized.contains("/target/")
                || normalized.contains("/build/")
                || normalized.contains("/.git/")
                || normalized.contains("/.idea/")
                || normalized.contains("/node_modules/");
    }
}
