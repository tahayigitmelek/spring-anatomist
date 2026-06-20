package dev.anatomist.web;

import dev.anatomist.core.model.AnalysisResult;

import java.time.Instant;

public record StoredAnalysis(String projectId, Instant analyzedAt, AnalysisResult result) {
}
