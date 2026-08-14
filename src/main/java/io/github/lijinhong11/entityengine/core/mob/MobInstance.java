package io.github.lijinhong11.entityengine.core.mob;

import io.github.lijinhong11.entityengine.core.model.MobDefinition;
import io.github.lijinhong11.entityengine.core.model.TriggeredSkill;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.CreatureSpawnEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class MobInstance {
    private final UUID instanceId;
    private final MobDefinition definition;
    private final LivingEntity entity;
    private final CreatureSpawnEvent.SpawnReason spawnReason;
    private final String spawnerId;
    private final Map<TriggeredSkill, Long> nextTriggerTick = new HashMap<>();
    private final Map<TriggeredSkill, Set<UUID>> playersInRange = new HashMap<>();
    private boolean active = true;
    private Entity lastDamageSource;
    private LivingEntity lastKiller;

    public MobInstance(UUID instanceId, MobDefinition definition, LivingEntity entity,
                       CreatureSpawnEvent.SpawnReason spawnReason, String spawnerId) {
        this.instanceId = Objects.requireNonNull(instanceId, "instanceId");
        this.definition = Objects.requireNonNull(definition, "definition");
        this.entity = Objects.requireNonNull(entity, "entity");
        this.spawnReason = Objects.requireNonNull(spawnReason, "spawnReason");
        this.spawnerId = spawnerId;
    }

    public UUID instanceId() { return instanceId; }
    public MobDefinition definition() { return definition; }
    public LivingEntity entity() { return entity; }
    public CreatureSpawnEvent.SpawnReason spawnReason() { return spawnReason; }
    public Optional<String> spawnerId() { return Optional.ofNullable(spawnerId); }
    public boolean active() { return active; }
    public void deactivate() { active = false; }
    public Map<TriggeredSkill, Long> nextTriggerTick() { return nextTriggerTick; }
    public Set<UUID> playersInRange(TriggeredSkill skill) {
        return playersInRange.computeIfAbsent(skill, ignored -> new HashSet<>());
    }
    public Optional<Entity> lastDamageSource() { return Optional.ofNullable(lastDamageSource); }
    public void lastDamageSource(Entity source) { lastDamageSource = source; }
    public Optional<LivingEntity> lastKiller() { return Optional.ofNullable(lastKiller); }
    public void lastKiller(LivingEntity killer) { lastKiller = killer; }
}
