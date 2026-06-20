package dev.anatomist.core.model;

import java.nio.file.Path;
import java.util.List;

public record PropertyModel(
        String key,
        String value,
        Path sourceFile,
        String profile,
        List<String> usedBy,
        boolean sensitive
) {
}
