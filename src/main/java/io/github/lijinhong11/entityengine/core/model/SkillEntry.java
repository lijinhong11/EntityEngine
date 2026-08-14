package io.github.lijinhong11.entityengine.core.model;

import java.util.List;
import java.util.Objects;

public record SkillEntry(
        MechanicCall mechanic, TargeterCall targeter, List<ConditionCall> conditions,
        double chance, int delayTicks
) {
    public SkillEntry {
        Objects.requireNonNull(mechanic, "mechanic");
        Objects.requireNonNull(targeter, "targeter");
        conditions = List.copyOf(Objects.requireNonNull(conditions, "conditions"));
        if (!Double.isFinite(chance) || chance < 0 || chance > 1) throw new IllegalArgumentException("Chance must be between 0 and 1");
        if (delayTicks < 0) throw new IllegalArgumentException("Delay must be nonnegative");
    }
}
