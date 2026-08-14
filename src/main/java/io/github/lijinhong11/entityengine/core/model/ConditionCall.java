package io.github.lijinhong11.entityengine.core.model;

import java.util.Map;

public record ConditionCall(String name, Map<String, String> args, boolean negated, String source) {
    public ConditionCall(String name, Map<String, String> args, boolean negated) { this(name, args, negated, name); }

    public ConditionCall {
        name = MechanicCall.normalizeName(name);
        args = MechanicCall.immutableArgs(args);
        source = java.util.Objects.requireNonNull(source, "source").trim();
    }
}
