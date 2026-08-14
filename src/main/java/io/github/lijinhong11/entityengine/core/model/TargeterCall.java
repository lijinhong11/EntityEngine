package io.github.lijinhong11.entityengine.core.model;

import java.util.Map;

public record TargeterCall(String name, Map<String, String> args, String source) {
    public TargeterCall(String name, Map<String, String> args) { this(name, args, name); }

    public TargeterCall {
        name = MechanicCall.normalizeName(name);
        args = MechanicCall.immutableArgs(args);
        source = java.util.Objects.requireNonNull(source, "source").trim();
    }

    public static TargeterCall self() {
        return new TargeterCall("self", Map.of(), "self");
    }
}
