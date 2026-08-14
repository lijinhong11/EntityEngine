package io.github.lijinhong11.entityengine.core.skill;

import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.Map;
import java.util.Objects;

/** Immutable input for a root skill cast. */
public record SkillInvocation(
        String skillId, Entity caster, Entity trigger, Entity initialTarget,
        Location origin, Map<String, Object> variables
) {
    public SkillInvocation {
        skillId = Objects.requireNonNull(skillId, "skillId").trim();
        if (skillId.isEmpty()) throw new IllegalArgumentException("skillId must not be blank");
        Objects.requireNonNull(caster, "caster");
        origin = Objects.requireNonNull(origin, "origin").clone();
        variables = Map.copyOf(Objects.requireNonNull(variables, "variables"));
    }

    @Override
    public Location origin() {
        return origin.clone();
    }
}
