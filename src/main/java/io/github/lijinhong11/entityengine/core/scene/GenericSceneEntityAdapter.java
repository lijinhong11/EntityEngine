package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import io.github.lijinhong11.mittellib.utils.components.ComponentUtils;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

class GenericSceneEntityAdapter implements SceneEntityAdapter {
    protected final Logger logger;

    GenericSceneEntityAdapter(Logger logger) {
        this.logger = logger;
    }

    @Override
    public boolean supports(EntityType type) {
        return true;
    }

    @Override
    public List<EntityData<?>> metadata(SceneDefinition.SceneEntityDefinition entity, Player viewer) {
        List<EntityData<?>> result = new ArrayList<>();
        appendBase(entity, result);
        return result;
    }

    protected void appendBase(SceneDefinition.SceneEntityDefinition entity, List<EntityData<?>> result) {
        if (entity.name() != null && !entity.name().isBlank()) {
            result.add(new EntityData<>(2, EntityDataTypes.OPTIONAL_ADV_COMPONENT,
                    Optional.of(ComponentUtils.deserialize(entity.name()))));
            result.add(new EntityData<>(3, EntityDataTypes.BOOLEAN, true));
        }
        if (entity.invisible()) result.add(new EntityData<>(0, EntityDataTypes.BYTE, (byte) 0x20));
    }

    protected ScenePropertyReader properties(SceneDefinition.SceneEntityDefinition entity) {
        return new ScenePropertyReader(entity.properties(), entity.id(), logger);
    }
}
