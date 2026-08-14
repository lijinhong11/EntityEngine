package io.github.lijinhong11.entityengine.core.skill;

import java.util.Map;

/** Compiles targeter arguments into an executable selector. */
@FunctionalInterface
public interface TargeterFactory {
    Targeter create(Map<String, String> args);
}
