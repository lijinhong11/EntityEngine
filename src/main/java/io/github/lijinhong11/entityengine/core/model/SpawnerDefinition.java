package io.github.lijinhong11.entityengine.core.model;

import java.util.List;
import java.util.Objects;

public record SpawnerDefinition(
        String id, String mobId, String world, double x, double y, double z, float yaw, float pitch,
        double radius, int amount, int maxMobs, int cooldownTicks, int warmupTicks,
        double activationRange, double leashRange, List<ConditionCall> conditions,
        List<String> onSpawnSkills, String encounterId
) {
    public SpawnerDefinition {
        id = SkillDefinition.required(id, "id");
        mobId = SkillDefinition.required(mobId, "mobId");
        world = SkillDefinition.required(world, "world");
        finite(x, "x"); finite(y, "y"); finite(z, "z");
        finite(yaw, "yaw"); finite(pitch, "pitch");
        nonnegative(radius, "radius");
        nonnegative(activationRange, "activationRange");
        nonnegative(leashRange, "leashRange");
        if (amount <= 0) throw new IllegalArgumentException("Amount must be positive");
        if (maxMobs < 0 || cooldownTicks < 0 || warmupTicks < 0) throw new IllegalArgumentException("Spawner limits and ticks must be nonnegative");
        conditions = List.copyOf(Objects.requireNonNull(conditions, "conditions"));
        onSpawnSkills = List.copyOf(Objects.requireNonNull(onSpawnSkills, "onSpawnSkills"));
        if (encounterId != null) encounterId = SkillDefinition.required(encounterId, "encounterId");
    }

    private static void finite(double value, String name) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException(name + " must be finite");
    }

    private static void nonnegative(double value, String name) {
        finite(value, name);
        if (value < 0) throw new IllegalArgumentException(name + " must be nonnegative");
    }
}
