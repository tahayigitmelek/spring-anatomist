package dev.anatomist.parser;

import java.nio.file.Path;
import java.util.List;

public record ProjectScan(
        Path rootPath,
        String projectName,
        String buildTool,
        int moduleCount,
        List<Path> javaFiles,
        List<Path> configurationFiles
) {
}
