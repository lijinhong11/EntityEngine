package io.github.lijinhong11.entityengine.core.skill;

/** Selects targets for a skill entry. */
@FunctionalInterface
public interface Targeter {
    TargetSelection select(SkillContext context);
}
