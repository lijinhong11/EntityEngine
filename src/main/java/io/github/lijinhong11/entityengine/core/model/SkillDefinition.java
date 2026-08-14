package io.github.lijinhong11.entityengine.core.model;

import java.util.List;
import java.util.Objects;

public record SkillDefinition(
        String id, int cooldownTicks, List<ConditionCall> conditions, List<SkillEntry> entries
) {
    public SkillDefinition {
        id = required(id, "id");
        if (cooldownTicks < 0) throw new IllegalArgumentException("Cooldown must be nonnegative");
        conditions = List.copyOf(Objects.requireNonNull(conditions, "conditions"));
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    }

    static String required(String value, String name) {
        String checked = Objects.requireNonNull(value, name).trim();
        if (checked.isEmpty()) throw new IllegalArgumentException(name + " must not be blank");
        return checked;
    }
}
