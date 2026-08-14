package io.github.lijinhong11.entityengine.core.integration.mythic;

import org.bukkit.entity.Entity;

import java.util.Optional;

/** Mythic mob lookup contract that does not expose MythicMobs classes. */
public interface MythicMobPredicate {
    MythicMobPredicate NONE = new MythicMobPredicate() {
        @Override public boolean isActiveMob(Entity entity) { return false; }
        @Override public Optional<String> mobId(Entity entity) { return Optional.empty(); }
    };

    boolean isActiveMob(Entity entity);
    Optional<String> mobId(Entity entity);
}
