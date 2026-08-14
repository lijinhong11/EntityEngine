package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.List;

public interface SceneEntityAdapter {
    boolean supports(EntityType type);

    List<EntityData<?>> metadata(SceneDefinition.SceneEntityDefinition entity, Player viewer);

    default int spawnData(SceneDefinition.SceneEntityDefinition entity, Player viewer, Location location) {
        return 0;
    }

    /** Converts logical scene yaw to the entity model's packet yaw convention. */
    default float renderYaw(float logicalYaw) {
        return logicalYaw;
    }
}
