package io.github.lijinhong11.entityengine.core.integration.mythic;

import io.github.lijinhong11.entityengine.core.skill.ConditionRegistry;
import io.github.lijinhong11.entityengine.core.skill.ExternalSkillProvider;
import io.github.lijinhong11.entityengine.core.skill.MechanicRegistry;
import io.github.lijinhong11.entityengine.core.skill.SkillContext;
import io.github.lijinhong11.entityengine.core.skill.SkillResult;
import io.github.lijinhong11.entityengine.core.skill.TargetSelection;
import io.github.lijinhong11.entityengine.core.skill.TargeterRegistry;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import io.github.lijinhong11.entityengine.core.api.DropApi;
import io.github.lijinhong11.entityengine.core.api.DropContext;
import io.github.lijinhong11.entityengine.core.skill.SkillRecursionGuard;
import io.github.lijinhong11.entityengine.core.model.MechanicCall;
import io.github.lijinhong11.entityengine.core.model.TargeterCall;
import io.github.lijinhong11.entityengine.core.model.ConditionCall;
import io.github.lijinhong11.entityengine.core.integration.mythic.components.EntityEngineComponents;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.mobs.MythicMob;
import io.lumine.mythic.api.skills.Skill;
import io.lumine.mythic.api.skills.SkillCaster;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.mobs.ActiveMob;
import io.lumine.mythic.core.skills.SkillMetadataImpl;
import io.lumine.mythic.core.skills.SkillTriggers;
import io.lumine.mythic.core.skills.SkillMechanic;
import io.lumine.mythic.core.skills.SkillTargeter;
import io.lumine.mythic.core.skills.SkillCondition;
import io.lumine.mythic.core.config.MythicLineConfigImpl;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.logging.Level;

/** EntityEngine-to-MythicMobs 5.13.0 compatibility bridge. */
public final class MythicBridge implements MythicMobPredicate, ExternalContentProvider {
    private final JavaPlugin plugin;
    private final MythicBukkit mythic;
    public MythicBridge(JavaPlugin plugin, Object earlyRegistration) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        MythicBukkit instance;
        org.bukkit.plugin.Plugin installed = plugin.getServer().getPluginManager().getPlugin("MythicMobs");
        if (installed == null || !installed.isEnabled()) {
            mythic = null;
            return;
        }
        try {
            instance = MythicBukkit.inst();
        } catch (RuntimeException | LinkageError exception) {
            plugin.getLogger().log(Level.WARNING, "Could not access the MythicMobs API", exception);
            instance = null;
        }
        mythic = instance;
    }

    public boolean isAvailable() {
        return mythic != null;
    }

    @Override
    public boolean exists(String id) {
        if (mythic == null || id == null || id.isBlank()) return false;
        try { return mythic.getSkillManager().getSkill(id).isPresent(); }
        catch (RuntimeException | LinkageError exception) { log("Could not query MythicMobs skill " + id, exception); return false; }
    }

    @Override
    public Set<String> ids() {
        if (mythic == null) return Set.of();
        try { return Set.copyOf(mythic.getSkillManager().getSkillNames()); }
        catch (RuntimeException | LinkageError exception) { log("Could not list MythicMobs skills", exception); return Set.of(); }
    }

    @Override
    public boolean cast(io.github.lijinhong11.entityengine.core.skill.SkillInvocation invocation) {
        Collection<Entity> targets = invocation.initialTarget() == null ? List.of() : List.of(invocation.initialTarget());
        return cast(invocation.skillId(), invocation.caster(), invocation.trigger(), targets, List.of(),
                invocation.origin(), invocation.variables());
    }

    @Override
    public boolean isActiveMob(Entity entity) {
        if (entity == null || mythic == null) return false;
        try {
            return mythic.getMobManager().isActiveMob(entity.getUniqueId());
        } catch (RuntimeException | LinkageError exception) {
            log("Could not query MythicMobs entity " + entity.getUniqueId(), exception);
            return false;
        }
    }

    @Override
    public Optional<String> mobId(Entity entity) {
        try {
            return activeMob(entity).map(mob -> mob.getType().getInternalName());
        } catch (RuntimeException | LinkageError exception) {
            log("Could not read MythicMob type", exception);
            return Optional.empty();
        }
    }

    public OptionalDouble mobLevel(Entity entity) {
        try {
            Optional<ActiveMob> mob = activeMob(entity);
            return mob.isPresent() ? OptionalDouble.of(mob.get().getLevel()) : OptionalDouble.empty();
        } catch (RuntimeException | LinkageError exception) {
            log("Could not read MythicMob level", exception);
            return OptionalDouble.empty();
        }
    }

    public Optional<Entity> spawn(String mobId, Location location, double level) {
        Objects.requireNonNull(mobId, "mobId");
        Objects.requireNonNull(location, "location");
        if (mythic == null) return Optional.empty();
        try {
            MythicMob type = mythic.getMobManager().getMythicMob(mobId).orElse(null);
            if (type == null) return Optional.empty();
            ActiveMob spawned = type.spawn(BukkitAdapter.adapt(location), level);
            return spawned == null ? Optional.empty() : Optional.ofNullable(spawned.getEntity().getBukkitEntity());
        } catch (RuntimeException | LinkageError exception) {
            log("Could not spawn MythicMob " + mobId, exception);
            return Optional.empty();
        }
    }

    @Override public java.util.Set<String> mobIds() {
        if (mythic == null) return java.util.Set.of();
        try { return java.util.Set.copyOf(mythic.getMobManager().getMobNames()); }
        catch (RuntimeException | LinkageError exception) { log("Could not list MythicMobs", exception); return java.util.Set.of(); }
    }

    @Override public Optional<Entity> spawnMob(String id, Location location, double level) { return spawn(id, location, level); }

    @Override public java.util.Set<String> dropIds() {
        if (mythic == null) return java.util.Set.of();
        try { return mythic.getDropManager().getDropTables().stream().map(io.lumine.mythic.core.drops.DropTable::getInternalName).collect(java.util.stream.Collectors.toUnmodifiableSet()); }
        catch (RuntimeException | LinkageError exception) { log("Could not list Mythic drop tables", exception); return java.util.Set.of(); }
    }

    @Override public boolean drop(String id, DropContext context) {
        if (mythic == null || context == null) return false;
        try {
            io.lumine.mythic.api.adapters.AbstractEntity trigger = BukkitAdapter.adapt(context.trigger() == null ? context.caster() : context.trigger());
            io.lumine.mythic.api.skills.SkillCaster caster = context.caster() == null ? null : mythic.getSkillManager().getCaster(BukkitAdapter.adapt(context.caster()));
            io.lumine.mythic.core.drops.DropTable table = mythic.getDropManager().getDropTable(id).orElse(null);
            if (table == null || caster == null) return false;
            io.lumine.mythic.core.drops.DropMetadataImpl metadata = new io.lumine.mythic.core.drops.DropMetadataImpl(caster, trigger);
            table.generate(metadata).drop(BukkitAdapter.adapt(context.location()));
            return true;
        } catch (RuntimeException | LinkageError exception) { log("Could not drop Mythic table " + id, exception); return false; }
    }

    @Override public java.util.Set<String> spawnerIds() {
        if (mythic == null) return java.util.Set.of();
        try { return mythic.getSpawnerManager().getSpawners().stream().map(io.lumine.mythic.core.spawning.spawners.MythicSpawner::getName).collect(java.util.stream.Collectors.toUnmodifiableSet()); }
        catch (RuntimeException | LinkageError exception) { log("Could not list Mythic spawners", exception); return java.util.Set.of(); }
    }

    @Override public boolean spawnerExists(String id) {
        if (mythic == null) return false;
        try { return mythic.getSpawnerManager().getSpawnerByName(id) != null; }
        catch (RuntimeException | LinkageError exception) {
            log("Could not query Mythic spawner " + id, exception);
            return false;
        }
    }

    @Override public boolean spawnerAction(String id, ExternalContentProvider.SpawnerAction action) {
        if (mythic == null) return false;
        try {
            io.lumine.mythic.core.spawning.spawners.MythicSpawner spawner = mythic.getSpawnerManager().getSpawnerByName(id);
            if (spawner == null) return false;
            switch (action) { case ENABLE -> spawner.Enable(); case DISABLE -> spawner.Disable(); case TRIGGER -> spawner.ActivateSpawner(); }
            return true;
        } catch (RuntimeException | LinkageError exception) { log("Could not operate Mythic spawner " + id, exception); return false; }
    }

    public boolean cast(String skillId, Entity caster, Entity trigger, Entity target, Location location) {
        Collection<Entity> targets = target == null ? List.of() : List.of(target);
        Collection<Location> locations = location == null ? List.of() : List.of(location);
        Location origin = location == null && caster != null ? caster.getLocation() : location;
        return cast(skillId, caster, trigger, targets, locations, origin, Map.of());
    }

    public void register(MechanicRegistry mechanics, TargeterRegistry targeters, ConditionRegistry conditions) {
        if (mythic == null) return;
        registerTargeter(targeters);
        registerCondition(conditions);
        mechanics.registerMythic(this::mythicMechanic);
        targeters.registerMythic(this::mythicTargeter);
        conditions.registerMythic(this::mythicCondition);
        EntityEngineComponents.bind(mechanics, targeters, conditions);
    }

    private void registerTargeter(TargeterRegistry registry) {
        registry.register("mythicmobsinradius", args -> {
            double radius = args.containsKey("r")
                    ? number(args, "r", 10, 0, Double.MAX_VALUE)
                    : number(args, "radius", 10, 0, Double.MAX_VALUE);
            return context -> {
                Location origin = context.origin();
                List<Entity> entities = origin.getWorld().getNearbyEntities(origin, radius, radius, radius).stream()
                        .filter(this::isActiveMob)
                        .sorted((left, right) -> Double.compare(left.getLocation().distanceSquared(origin),
                                right.getLocation().distanceSquared(origin)))
                        .toList();
                return TargetSelection.entities(entities);
            };
        });
    }

    private void registerCondition(ConditionRegistry registry) {
        registry.register("mythicmob", args -> {
            String id = optionalEither(args, "id", "type");
            double minimum = number(args, "min-level", 0, 0, Double.MAX_VALUE);
            double maximum = number(args, "max-level", Double.MAX_VALUE, 0, Double.MAX_VALUE);
            if (minimum > maximum) throw new IllegalArgumentException("min-level must not exceed max-level");
            return context -> {
                Entity subject = context.target();
                Optional<ActiveMob> active = activeMob(subject);
                return active.isPresent()
                        && (id == null || id.equalsIgnoreCase(active.get().getType().getInternalName()))
                        && active.get().getLevel() >= minimum && active.get().getLevel() <= maximum;
            };
        });
    }

    private io.github.lijinhong11.entityengine.core.skill.Mechanic mythicMechanic(MechanicCall call) {
        String name = mythicName(call.name());
        SkillMechanic mechanic = mythic.getSkillManager().getMechanic(mythicSource(call.source()));
        if (mechanic == null) throw new IllegalArgumentException("Unknown Mythic mechanic: " + name);
        return context -> {
            if (!SkillRecursionGuard.enter()) return SkillResult.ERROR;
            try { return mechanic.execute(metadata(context)) ? SkillResult.SUCCESS : SkillResult.ERROR; }
            finally { SkillRecursionGuard.exit(); }
        };
    }

    private io.github.lijinhong11.entityengine.core.skill.Targeter mythicTargeter(TargeterCall call) {
        String name = mythicName(call.name());
        MythicLineConfigImpl config = MythicLineConfigImpl.of(mythicSource(call.source()));
        SkillTargeter targeter = mythic.getSkillManager().getTargeter(name, config);
        if (targeter == null) throw new IllegalArgumentException("Unknown Mythic targeter: " + name);
        return context -> {
            if (!SkillRecursionGuard.enter()) return TargetSelection.EMPTY;
            try {
                io.lumine.mythic.api.skills.SkillMetadata result = mythic.getSkillManager().processTargets(metadata(context), targeter);
                List<Entity> entities = result.getEntityTargets().stream().map(AbstractEntity::getBukkitEntity).toList();
                List<Location> locations = result.getLocationTargets().stream().map(BukkitAdapter::adapt).toList();
                return new TargetSelection(entities, locations);
            } finally { SkillRecursionGuard.exit(); }
        };
    }

    private io.github.lijinhong11.entityengine.core.skill.Condition mythicCondition(ConditionCall call) {
        String name = mythicName(call.name());
        String subject = call.args().getOrDefault("subject", "target").toLowerCase(java.util.Locale.ROOT);
        SkillCondition condition = mythic.getSkillManager().getCondition(mythicSource(call.source()));
        if (condition == null) throw new IllegalArgumentException("Unknown Mythic condition: " + name);
        return context -> {
            io.lumine.mythic.api.skills.SkillMetadata metadata = metadata(context);
            return switch (subject) {
                case "caster" -> condition.evaluateCaster(metadata);
                case "trigger" -> condition.evaluateTrigger(metadata);
                case "target", "targets" -> condition.evaluateTargets(metadata);
                default -> throw new IllegalArgumentException("Unsupported Mythic condition subject: " + subject);
            };
        };
    }

    private static String mythicName(String name) {
        return name.regionMatches(true, 0, "mm:", 0, 3) ? name.substring(3) : name;
    }

    private static String mythicSource(String source) {
        return source.regionMatches(true, 0, "mm:", 0, 3) ? source.substring(3) : source;
    }

    private SkillMetadataImpl metadata(SkillContext context) {
        SkillCaster caster = mythic.getSkillManager().getCaster(BukkitAdapter.adapt(context.caster()));
        if (caster == null) throw new IllegalArgumentException("Entity is not a Mythic skill caster");
        AbstractEntity trigger = BukkitAdapter.adapt(context.trigger() == null ? context.caster() : context.trigger());
        Collection<AbstractEntity> entities = context.entityTargets().stream().map(BukkitAdapter::adapt).toList();
        Collection<AbstractLocation> locations = context.locationTargets().stream().map(BukkitAdapter::adapt).toList();
        SkillMetadataImpl metadata = new SkillMetadataImpl(SkillTriggers.API, caster, trigger,
                BukkitAdapter.adapt(context.origin()), entities, locations, caster.getPower());
        context.variables().forEach((key, value) -> metadata.setMetadata(key, value));
        return metadata.setMetadata("__entityengine_bridge_depth", SkillRecursionGuard.depth());
    }

    private boolean cast(String skillId, Entity caster, Entity trigger, Collection<Entity> targets,
                          Collection<Location> locations, Location origin, Map<String, Object> variables) {
        if (mythic == null || caster == null || origin == null) return false;
        try {
            Skill skill = mythic.getSkillManager().getSkill(skillId).orElse(null);
            SkillCaster skillCaster = mythic.getSkillManager().getCaster(BukkitAdapter.adapt(caster));
            if (skill == null || skillCaster == null) return false;
            AbstractEntity adaptedTrigger = BukkitAdapter.adapt(trigger == null ? caster : trigger);
            Collection<AbstractEntity> adaptedTargets = targets.stream().map(BukkitAdapter::adapt).toList();
            Collection<AbstractLocation> adaptedLocations = locations.stream().map(BukkitAdapter::adapt).toList();
            SkillMetadataImpl metadata = new SkillMetadataImpl(SkillTriggers.API, skillCaster, adaptedTrigger,
                    BukkitAdapter.adapt(origin), adaptedTargets, adaptedLocations, skillCaster.getPower());
            variables.forEach(metadata::setMetadata);
            metadata.setMetadata("__entityengine_bridge_depth", SkillRecursionGuard.depth());
            return skill.executeIfUsable(metadata);
        } catch (RuntimeException | LinkageError exception) {
            log("Could not cast MythicMobs skill " + skillId, exception);
            return false;
        }
    }

    private Optional<ActiveMob> activeMob(Entity entity) {
        if (entity == null || mythic == null) return Optional.empty();
        try {
            return mythic.getMobManager().getSkillCaster(entity.getUniqueId())
                    .filter(ActiveMob.class::isInstance).map(ActiveMob.class::cast);
        } catch (RuntimeException | LinkageError exception) {
            log("Could not query MythicMob " + entity.getUniqueId(), exception);
            return Optional.empty();
        }
    }

    private void log(String message, Throwable exception) {
        plugin.getLogger().log(Level.WARNING, message, exception);
    }

    private static String optionalEither(Map<String, String> args, String primary, String alternate) {
        String value = args.get(primary);
        if (value == null || value.isBlank()) value = args.get(alternate);
        return value == null || value.isBlank() ? null : value;
    }

    private static double number(Map<String, String> args, String key, double fallback, double min, double max) {
        String raw = args.get(key);
        double value;
        try { value = raw == null ? fallback : Double.parseDouble(raw); }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("Invalid number for " + key + ": " + raw); }
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException(key + " is out of range");
        return value;
    }

}
