package dev.anatomist.web;

import jakarta.validation.constraints.NotBlank;

public record AnalyzeRequest(@NotBlank String path) {
}
