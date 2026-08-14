package io.github.lijinhong11.entityengine.core.skill;

import io.github.lijinhong11.entityengine.core.config.ConfigSnapshot;

import java.util.Objects;

/** The sole owner of shared skill namespace and local-first resolution semantics. */
public final class SkillResolver {
    private final ExternalSkillProvider external;

    public SkillResolver(ExternalSkillProvider external) {
        this.external = Objects.requireNonNull(external, "external");
    }

    public boolean exists(String raw, ConfigSnapshot snapshot) {
        SkillReference reference;
        try { reference = SkillReference.parse(raw); }
        catch (IllegalArgumentException exception) { return false; }
        return switch (reference.namespace()) {
            case LOCAL -> snapshot.skill(reference.id()).isPresent();
            case MYTHIC -> external.exists(reference.id());
            case UNQUALIFIED -> snapshot.skill(reference.id()).isPresent() || external.exists(reference.id());
        };
    }

    public Resolution resolve(String raw, ConfigSnapshot snapshot) {
        SkillReference reference;
        try { reference = SkillReference.parse(raw); }
        catch (IllegalArgumentException exception) { return Resolution.MISSING; }
        return switch (reference.namespace()) {
            case LOCAL -> snapshot.skill(reference.id()).isPresent() ? new Resolution(true, reference.id()) : Resolution.MISSING;
            case MYTHIC -> external.exists(reference.id()) ? new Resolution(false, reference.id()) : Resolution.MISSING;
            case UNQUALIFIED -> snapshot.skill(reference.id()).isPresent()
                    ? new Resolution(true, reference.id())
                    : external.exists(reference.id()) ? new Resolution(false, reference.id()) : Resolution.MISSING;
        };
    }

    public record Resolution(boolean local, String id) {
        public static final Resolution MISSING = new Resolution(false, "");
    }
}
