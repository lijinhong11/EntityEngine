package io.github.lijinhong11.entityengine.core.skill;

import java.util.Map;

/** Compiles condition arguments into an executable predicate. */
@FunctionalInterface
public interface ConditionFactory {
    Condition create(Map<String, String> args);
}
