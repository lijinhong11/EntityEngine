package io.github.lijinhong11.entityengine.core.api;

import io.github.lijinhong11.entityengine.core.model.MobDefinition;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface MobApi {
    Set<String> ids();
    Optional<MobDefinition> definition(String id);
    Optional<MobView> spawn(String id, Location location);
    Optional<MobView> mob(UUID entityId);
    boolean remove(UUID entityId);
    boolean exists(String id);

    record MobView(UUID id, String definitionId, LivingEntity entity) { }
}
