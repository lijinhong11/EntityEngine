package io.github.lijinhong11.entityengine.core.api;

import io.github.lijinhong11.entityengine.core.model.SpawnerDefinition;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public interface SpawnerApi {
    Set<String> ids();
    Optional<SpawnerDefinition> definition(String id);
    Collection<SpawnerView> active();
    default Collection<SpawnerView> list() { return active(); }
    default Optional<SpawnerDefinition> find(String id) { return definition(id); }
    boolean start(String id);
    boolean stop(String id);
    default boolean enable(String id) { return start(id); }
    default boolean disable(String id) { return stop(id); }
    default boolean trigger(String id) { return false; }
    boolean exists(String id);

    record SpawnerView(String id, boolean active, int mobCount) { }
}
