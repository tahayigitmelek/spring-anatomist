package dev.anatomist.parser;

import com.github.javaparser.JavaParser;
import com.github.javaparser.ParserConfiguration;

import java.nio.file.Path;
import java.util.List;

public class JavaSourceParser {
    private final JavaParser javaParser = new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21));

    public List<SourceFile> parse(List<Path> javaFiles) {
        return javaFiles.stream()
                .map(this::parse)
                .flatMap(List::stream)
                .toList();
    }

    private List<SourceFile> parse(Path path) {
        try {
            var result = javaParser.parse(path);
            return result.getResult()
                    .map(compilationUnit -> List.of(new SourceFile(path, compilationUnit)))
                    .orElseGet(List::of);
        } catch (Exception exception) {
            return List.of();
        }
    }
}
