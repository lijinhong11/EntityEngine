package io.github.lijinhong11.entityengine.core.config;

import java.util.List;
import java.util.Objects;

public record ConfigLoadResult(ConfigSnapshot snapshot, List<ConfigDiagnostic> diagnostics) {
    public ConfigLoadResult {
        Objects.requireNonNull(snapshot, "snapshot");
        diagnostics = List.copyOf(Objects.requireNonNull(diagnostics, "diagnostics"));
    }

    public boolean successful() {
        return diagnostics.stream().noneMatch(diagnostic ->
                diagnostic.severity() == ConfigDiagnostic.Severity.ERROR);
    }
}
