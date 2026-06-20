package dev.anatomist.core.model;

import java.util.List;

public record CircularDependencyModel(List<String> beanPath) {
}
