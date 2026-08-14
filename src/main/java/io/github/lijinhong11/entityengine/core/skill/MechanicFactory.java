package io.github.lijinhong11.entityengine.core.skill;

import java.util.Map;

/** Compiles mechanic arguments into an executable action. */
@FunctionalInterface
public interface MechanicFactory {
    Mechanic create(Map<String, String> args);
}
