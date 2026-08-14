package io.github.lijinhong11.entityengine.core.api;

import java.util.Set;

public interface DropApi {
    Set<String> ids();
    boolean exists(String id);
    boolean drop(String id, DropContext context);
}
