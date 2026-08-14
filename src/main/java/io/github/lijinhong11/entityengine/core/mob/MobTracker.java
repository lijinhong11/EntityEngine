package io.github.lijinhong11.entityengine.core.mob;

import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.model.MobDefinition;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public final class MobTracker {
    private final DefinitionRegistry definitions;
    private final JavaPlugin plugin;
    private final Map<UUID, MobInstance> byEntity = new LinkedHashMap<>();
    private final Map<UUID, MobInstance> byInstance = new LinkedHashMap<>();
    private final NamespacedKey mobIdKey;
    private final NamespacedKey instanceIdKey;
    private final NamespacedKey spawnerIdKey;

    public MobTracker(JavaPlugin plugin, DefinitionRegistry definitions) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        mobIdKey = new NamespacedKey(plugin, "mob_id");
        instanceIdKey = new NamespacedKey(plugin, "instance_id");
        spawnerIdKey = new NamespacedKey(plugin, "spawner_id");
    }

    public void tag(MobInstance mob) {
        PersistentDataContainer data = mob.entity().getPersistentDataContainer();
        data.set(mobIdKey, PersistentDataType.STRING, mob.definition().id());
        data.set(instanceIdKey, PersistentDataType.STRING, mob.instanceId().toString());
        mob.spawnerId().ifPresent(value -> data.set(spawnerIdKey, PersistentDataType.STRING, value));
    }

    public void register(MobInstance mob) {
        Objects.requireNonNull(mob, "mob");
        if (byEntity.putIfAbsent(mob.entity().getUniqueId(), mob) != null
                || byInstance.putIfAbsent(mob.instanceId(), mob) != null) {
            byEntity.remove(mob.entity().getUniqueId(), mob);
            throw new IllegalArgumentException("Mob is already tracked: " + mob.instanceId());
        }
    }

    public Optional<MobInstance> byEntity(UUID id) { return Optional.ofNullable(byEntity.get(id)); }
    public Optional<MobInstance> byInstance(UUID id) { return Optional.ofNullable(byInstance.get(id)); }
    public Collection<MobInstance> snapshot() { return new ArrayList<>(byInstance.values()); }

    public Optional<MobInstance> unregister(UUID entityId) {
        MobInstance mob = byEntity.remove(entityId);
        if (mob != null) {
            byInstance.remove(mob.instanceId(), mob);
            mob.deactivate();
        }
        return Optional.ofNullable(mob);
    }

    public int recover(Iterable<World> worlds) {
        int recovered = 0;
        for (World world : worlds) for (LivingEntity entity : world.getLivingEntities()) {
            if (recover(entity).isPresent()) recovered++;
        }
        return recovered;
    }

    public Optional<MobInstance> recover(LivingEntity entity) {
        if (byEntity.containsKey(entity.getUniqueId())) return byEntity(entity.getUniqueId());
        PersistentDataContainer data = entity.getPersistentDataContainer();
        String mobId = data.get(mobIdKey, PersistentDataType.STRING);
        if (mobId == null) return Optional.empty();
        MobDefinition definition = definitions.snapshot().mob(mobId).orElse(null);
        if (definition == null) {
            plugin.getLogger().warning("Ignoring tagged entity " + entity.getUniqueId() + " with unknown mob definition " + mobId);
            return Optional.empty();
        }
        UUID instanceId;
        try {
            String stored = data.get(instanceIdKey, PersistentDataType.STRING);
            instanceId = stored == null ? UUID.randomUUID() : UUID.fromString(stored);
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Replacing invalid mob instance id on entity " + entity.getUniqueId());
            instanceId = UUID.randomUUID();
        }
        MobInstance mob = new MobInstance(instanceId, definition, entity, CreatureSpawnEvent.SpawnReason.CUSTOM,
                data.get(spawnerIdKey, PersistentDataType.STRING));
        tag(mob);
        register(mob);
        return Optional.of(mob);
    }
}
