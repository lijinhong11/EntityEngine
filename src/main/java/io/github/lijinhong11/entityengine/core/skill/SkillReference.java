package io.github.lijinhong11.entityengine.core.skill;

import java.util.Locale;
import java.util.Objects;

/** Parsed shared reference. The id after mm: is deliberately case-preserving. */
public record SkillReference(Namespace namespace, String id) {
    public enum Namespace { LOCAL, MYTHIC, UNQUALIFIED }

    public SkillReference {
        namespace = Objects.requireNonNull(namespace, "namespace");
        id = Objects.requireNonNull(id, "id").trim();
        if (id.isEmpty()) throw new IllegalArgumentException("Skill ID must not be blank");
    }

    public static SkillReference parse(String raw) {
        Objects.requireNonNull(raw, "raw");
        String value = raw.trim();
        int separator = value.indexOf(':');
        if (separator < 0) return new SkillReference(Namespace.UNQUALIFIED, value);
        String prefix = value.substring(0, separator).toLowerCase(Locale.ROOT);
        String id = value.substring(separator + 1).trim();
        return switch (prefix) {
            case "ee" -> new SkillReference(Namespace.LOCAL, id);
            case "mm" -> new SkillReference(Namespace.MYTHIC, id);
            default -> throw new IllegalArgumentException("Unknown skill namespace: " + value.substring(0, separator));
        };
    }
}
