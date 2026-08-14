package io.github.lijinhong11.entityengine.core.skill;

import io.github.lijinhong11.entityengine.core.api.DropApi;
import io.github.lijinhong11.entityengine.core.api.DropContext;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.Optional;
import java.util.Set;

/** Optional external content boundary. Implementations must not leak external API types. */
public interface ExternalContentProvider extends ExternalSkillProvider {
    ExternalContentProvider NONE = new ExternalContentProvider() {
        @Override public boolean exists(String id) { return false; }
        @Override public boolean cast(SkillInvocation invocation) { return false; }
        @Override public Set<String> mobIds() { return Set.of(); }
        @Override public Optional<Entity> spawnMob(String id, Location location, double level) { return Optional.empty(); }
        @Override public Set<String> dropIds() { return Set.of(); }
        @Override public boolean drop(String id, DropContext context) { return false; }
        @Override public Set<String> spawnerIds() { return Set.of(); }
        @Override public boolean spawnerExists(String id) { return false; }
        @Override public boolean spawnerAction(String id, SpawnerAction action) { return false; }
    };

    Set<String> mobIds();
    Optional<Entity> spawnMob(String id, Location location, double level);
    Set<String> dropIds();
    boolean drop(String id, DropContext context);
    Set<String> spawnerIds();
    boolean spawnerExists(String id);
    boolean spawnerAction(String id, SpawnerAction action);

    enum SpawnerAction { ENABLE, DISABLE, TRIGGER }
}
