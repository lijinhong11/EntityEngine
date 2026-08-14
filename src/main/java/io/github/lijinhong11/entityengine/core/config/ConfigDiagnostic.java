package io.github.lijinhong11.entityengine.core.config;

import java.nio.file.Path;
import java.util.Objects;

public record ConfigDiagnostic(Severity severity, Path file, String path, String message) {
    public ConfigDiagnostic {
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(file, "file");
        path = Objects.requireNonNull(path, "path");
        message = Objects.requireNonNull(message, "message");
    }

    public enum Severity {
        ERROR,
        WARNING
    }
}
