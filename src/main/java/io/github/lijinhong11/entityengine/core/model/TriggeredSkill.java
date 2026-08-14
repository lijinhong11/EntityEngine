package io.github.lijinhong11.entityengine.core.model;

import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

public record TriggeredSkill(
        TriggerType trigger, String skillId, TargeterCall targeter, double chance,
        OptionalInt intervalTicks, List<ConditionCall> conditions
) {
    public TriggeredSkill {
        Objects.requireNonNull(trigger, "trigger");
        skillId = SkillDefinition.required(skillId, "skillId");
        Objects.requireNonNull(targeter, "targeter");
        Objects.requireNonNull(intervalTicks, "intervalTicks");
        conditions = List.copyOf(Objects.requireNonNull(conditions, "conditions"));
        if (!Double.isFinite(chance) || chance < 0 || chance > 1) throw new IllegalArgumentException("Chance must be between 0 and 1");
        if (intervalTicks.isPresent() && intervalTicks.getAsInt() < 0) throw new IllegalArgumentException("Interval must be nonnegative");
        if (trigger == TriggerType.TIMER && intervalTicks.isEmpty()) throw new IllegalArgumentException("TIMER trigger requires an interval");
    }

    public enum TriggerType {
        SPAWN, DESPAWN, DEATH, DAMAGED, ATTACK, KILL, INTERACT, TARGET, TIMER,
        PLAYER_ENTER_RANGE, PLAYER_LEAVE_RANGE
    }
}
