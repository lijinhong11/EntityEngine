package io.github.lijinhong11.entityengine.core.skill;

/** Executable skill action. */
@FunctionalInterface
public interface Mechanic {
    SkillResult execute(SkillContext context);
}
