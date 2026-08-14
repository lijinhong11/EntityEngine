package io.github.lijinhong11.entityengine.core.skill;

/** Tests current skill state and targets. */
@FunctionalInterface
public interface Condition {
    boolean test(SkillContext context);
}
