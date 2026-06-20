package dev.anatomist.web;

import dev.anatomist.core.model.AnalysisResult;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@Component
public class AnalysisState {
    private final AtomicReference<StoredAnalysis> current = new AtomicReference<>();

    public StoredAnalysis save(AnalysisResult result) {
        StoredAnalysis storedAnalysis = new StoredAnalysis(UUID.randomUUID().toString(), Instant.now(), result);
        current.set(storedAnalysis);
        return storedAnalysis;
    }

    public Optional<StoredAnalysis> current() {
        return Optional.ofNullable(current.get());
    }

    public void clear() {
        current.set(null);
    }

    public AnalysisResult currentResult() {
        return current().map(StoredAnalysis::result).orElseGet(AnalysisResult::empty);
    }
}
