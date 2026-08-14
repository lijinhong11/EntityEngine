package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.logging.Logger;

final class InteractionSceneEntityAdapter extends GenericSceneEntityAdapter {
    InteractionSceneEntityAdapter(Logger logger) { super(logger); }

    @Override public boolean supports(EntityType type) { return type == EntityType.INTERACTION; }

    @Override
    public List<EntityData<?>> metadata(SceneDefinition.SceneEntityDefinition entity, Player viewer) {
        ScenePropertyReader p = properties(entity);
        return List.of(new EntityData<>(8, EntityDataTypes.FLOAT, (float) p.number("InteractWidth", 1)),
                new EntityData<>(9, EntityDataTypes.FLOAT, (float) p.number("InteractHeight", 1)),
                new EntityData<>(10, EntityDataTypes.BOOLEAN, true));
    }
}
