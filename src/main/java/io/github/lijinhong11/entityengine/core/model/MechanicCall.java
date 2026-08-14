package io.github.lijinhong11.entityengine.core.model;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public record MechanicCall(String name, Map<String, String> args, String source) {
    public MechanicCall(String name, Map<String, String> args) { this(name, args, name); }

    public MechanicCall {
        name = normalizeName(name);
        args = immutableArgs(args);
        source = Objects.requireNonNull(source, "source").trim();
        if (source.isEmpty()) throw new IllegalArgumentException("Call source must not be blank");
    }

    static String normalizeName(String name) {
        String normalized = Objects.requireNonNull(name, "name").trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) throw new IllegalArgumentException("Call name must not be blank");
        return normalized;
    }

    static Map<String, String> immutableArgs(Map<String, String> args) {
        Objects.requireNonNull(args, "args");
        Map<String, String> copy = new LinkedHashMap<>();
        args.forEach((key, value) -> copy.put(
                Objects.requireNonNull(key, "argument key").toLowerCase(Locale.ROOT),
                Objects.requireNonNull(value, "argument value")));
        return Map.copyOf(copy);
    }
}
