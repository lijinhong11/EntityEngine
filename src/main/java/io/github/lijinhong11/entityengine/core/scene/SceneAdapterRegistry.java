package io.github.lijinhong11.entityengine.core.scene;

import org.bukkit.entity.EntityType;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

public final class SceneAdapterRegistry {
    private final Map<EntityType, SceneEntityAdapter> adapters = new EnumMap<>(EntityType.class);
    private final SceneEntityAdapter fallback;

    public SceneAdapterRegistry(java.util.logging.Logger logger) {
        fallback = new GenericSceneEntityAdapter(logger);
        register(new DisplaySceneEntityAdapter(logger));
        register(new ArmorStandSceneEntityAdapter(logger));
        register(new MannequinSceneEntityAdapter(logger));
        register(new ItemFrameSceneEntityAdapter(logger));
        register(new InteractionSceneEntityAdapter(logger));
    }

    public void register(SceneEntityAdapter adapter) {
        Objects.requireNonNull(adapter, "adapter");
        for (EntityType type : EntityType.values()) if (adapter.supports(type)) adapters.put(type, adapter);
    }

    public SceneEntityAdapter adapter(EntityType type) {
        return adapters.getOrDefault(type, fallback);
    }
}
