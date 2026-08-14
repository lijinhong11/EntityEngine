package io.github.lijinhong11.entityengine.core.mob;

import io.github.lijinhong11.entityengine.core.api.MobApi;
import io.github.lijinhong11.entityengine.core.bossbar.BossBarService;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.equipment.EquipmentService;
import io.github.lijinhong11.entityengine.core.model.MobDefinition;
import io.github.lijinhong11.entityengine.core.model.TriggeredSkill;
import io.github.lijinhong11.entityengine.core.content.ContentReference;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import io.github.lijinhong11.entityengine.core.skill.SkillReference;
import io.github.lijinhong11.entityengine.core.skill.SkillRecursionGuard;
import io.github.lijinhong11.mittellib.utils.components.ComponentUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

public final class MobService implements MobApi {
    private final JavaPlugin plugin;
    private final DefinitionRegistry definitions;
    private final MobTracker tracker;
    private final EquipmentService equipment;
    private final BossBarService bossBars;
    private final TriggerDispatcher triggers;
    private final ExternalContentProvider external;
    private BukkitTask tickTask;
    private boolean stopped;

    public MobService(JavaPlugin plugin, DefinitionRegistry definitions, MobTracker tracker,
                      EquipmentService equipment, BossBarService bossBars, TriggerDispatcher triggers,
                      ExternalContentProvider external) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.tracker = Objects.requireNonNull(tracker, "tracker");
        this.equipment = Objects.requireNonNull(equipment, "equipment");
        this.bossBars = Objects.requireNonNull(bossBars, "bossBars");
        this.triggers = Objects.requireNonNull(triggers, "triggers");
        this.external = Objects.requireNonNull(external, "external");
        tickTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    @Override public Set<String> ids() {
        TreeSet<String> result = new TreeSet<>();
        definitions.snapshot().mobs().values().forEach(mob -> result.add("ee:" + mob.id()));
        external.mobIds().forEach(id -> result.add("mm:" + id));
        return java.util.Collections.unmodifiableSet(result);
    }
    @Override public Optional<MobDefinition> definition(String id) {
        SkillReference reference;
        try { reference = ContentReference.parse(id); }
        catch (IllegalArgumentException exception) { return Optional.empty(); }
        return reference.namespace() == SkillReference.Namespace.MYTHIC
                ? Optional.empty() : definitions.snapshot().mob(reference.id());
    }
    @Override public boolean exists(String id) { return resolve(id) != Resolution.MISSING; }
    @Override public Optional<MobView> spawn(String id, Location location) {
        requireMainThread();
        Objects.requireNonNull(location, "location");
        Resolution resolution = resolve(id);
        if (resolution == Resolution.MISSING) return Optional.empty();
        if (resolution.local()) return spawnLocal(resolution.id(), location, CreatureSpawnEvent.SpawnReason.CUSTOM, null)
                .map(MobService::view);
        if (!SkillRecursionGuard.enter()) return Optional.empty();
        try {
            return external.spawnMob(resolution.id(), location, 1).filter(LivingEntity.class::isInstance)
                    .map(LivingEntity.class::cast)
                    .map(entity -> new MobView(entity.getUniqueId(), "mm:" + resolution.id(), entity));
        } finally { SkillRecursionGuard.exit(); }
    }

    public Optional<MobInstance> spawn(String id, Location location, CreatureSpawnEvent.SpawnReason reason, String spawnerId) {
        Resolution resolution = resolve(id);
        if (resolution == Resolution.MISSING || !resolution.local()) return Optional.empty();
        return spawnLocal(resolution.id(), location, reason, spawnerId);
    }

    private Optional<MobInstance> spawnLocal(String id, Location location, CreatureSpawnEvent.SpawnReason reason, String spawnerId) {
        requireMainThread();
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(location.getWorld(), "location world");
        if (stopped) return Optional.empty();
        MobDefinition definition = definition(id).orElse(null);
        if (definition == null || !definition.type().isAlive()) return Optional.empty();
        Entity spawned = null;
        MobInstance registered = null;
        try {
            spawned = location.getWorld().spawnEntity(location, definition.type(), reason);
            if (!(spawned instanceof LivingEntity living)) throw new IllegalStateException("Mob type is not living: " + definition.type());
            MobInstance mob = new MobInstance(UUID.randomUUID(), definition, living, reason, spawnerId);
            apply(living, definition);
            equipment.apply(living, definition.equipment());
            tracker.tag(mob);
            tracker.register(mob);
            registered = mob;
            bossBars.open(mob);
            triggers.dispatch(mob, TriggeredSkill.TriggerType.SPAWN, null, living, Map.of());
            return Optional.of(mob);
        } catch (RuntimeException exception) {
            if (registered != null) closeAndUnregister(registered);
            if (spawned != null) spawned.remove();
            plugin.getLogger().severe("Could not spawn managed mob " + id + ": " + exception.getMessage());
            return Optional.empty();
        }
    }

    private Resolution resolve(String raw) {
        SkillReference reference;
        try { reference = ContentReference.parse(raw); }
        catch (IllegalArgumentException exception) { return Resolution.MISSING; }
        boolean local = definitions.snapshot().mob(reference.id()).isPresent();
        return switch (reference.namespace()) {
            case LOCAL -> local ? new Resolution(true, reference.id()) : Resolution.MISSING;
            case MYTHIC -> external.mobIds().contains(reference.id())
                    ? new Resolution(false, reference.id()) : Resolution.MISSING;
            case UNQUALIFIED -> local ? new Resolution(true, reference.id())
                    : external.mobIds().contains(reference.id()) ? new Resolution(false, reference.id()) : Resolution.MISSING;
        };
    }

    private record Resolution(boolean local, String id) {
        private static final Resolution MISSING = new Resolution(false, "");
    }

    @Override public Optional<MobView> mob(UUID entityId) { return tracker.byEntity(entityId).map(MobService::view); }
    public Optional<MobInstance> instance(UUID entityId) { return tracker.byEntity(entityId); }

    @Override public boolean remove(UUID entityId) { return remove(entityId, true); }
    public boolean remove(UUID entityId, boolean removeEntity) {
        requireMainThread();
        MobInstance mob = tracker.byEntity(entityId).orElse(null);
        if (mob == null) return false;
        triggers.dispatch(mob, TriggeredSkill.TriggerType.DESPAWN, null, null, Map.of());
        closeAndUnregister(mob);
        if (removeEntity && mob.entity().isValid()) mob.entity().remove();
        return true;
    }

    public int recoverLoadedMobs() {
        requireMainThread();
        int count = tracker.recover(Bukkit.getWorlds());
        tracker.snapshot().forEach(bossBars::open);
        return count;
    }

    public void closeAndUnregister(MobInstance mob) {
        bossBars.close(mob);
        tracker.unregister(mob.entity().getUniqueId());
    }

    public void shutdown(boolean despawnMobs) {
        requireMainThread();
        stopped = true;
        if (tickTask != null) tickTask.cancel();
        tickTask = null;
        for (MobInstance mob : tracker.snapshot()) {
            if (despawnMobs) {
                triggers.dispatch(mob, TriggeredSkill.TriggerType.DESPAWN, null, null, Map.of("shutdown", true));
                closeAndUnregister(mob);
                if (mob.entity().isValid()) mob.entity().remove();
            } else closeAndUnregister(mob);
        }
        bossBars.shutdown();
    }

    private void tick() {
        long tick = Bukkit.getCurrentTick();
        for (MobInstance mob : tracker.snapshot()) {
            if (!mob.entity().isValid() || mob.entity().isDead()) closeAndUnregister(mob);
            else triggers.tick(mob, tick);
        }
    }

    private static void apply(LivingEntity entity, MobDefinition definition) {
        entity.customName(ComponentUtils.deserialize(definition.display()));
        entity.setCustomNameVisible(definition.options().alwaysShowName());
        AttributeInstance health = entity.getAttribute(Attribute.MAX_HEALTH);
        if (health == null) throw new IllegalStateException("Entity has no max health attribute");
        health.setBaseValue(definition.health());
        entity.setHealth(definition.health());
        AttributeInstance damage = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        if (damage != null) damage.setBaseValue(definition.damage());
        entity.setAI(definition.options().ai());
        entity.setInvulnerable(definition.options().invulnerable());
        entity.setSilent(definition.options().silent());
    }

    private static MobView view(MobInstance mob) {
        return new MobView(mob.entity().getUniqueId(), "ee:" + mob.definition().id(), mob.entity());
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("MobService must run on the server thread");
    }
}
