package io.github.lijinhong11.entityengine.core.bootstrap;

import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.github.lijinhong11.entityengine.core.api.MobApi;
import io.github.lijinhong11.entityengine.core.bossbar.BossBarService;
import io.github.lijinhong11.entityengine.core.config.ConfigSnapshot;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.drop.DropService;
import io.github.lijinhong11.entityengine.core.scene.SceneService;
import io.github.lijinhong11.entityengine.core.integration.mythic.MythicIntegration;
import io.github.lijinhong11.entityengine.core.integration.mythic.MythicMobPredicate;
import io.github.lijinhong11.entityengine.core.mob.ManagedMobRuntime;
import io.github.lijinhong11.entityengine.core.mob.MobService;
import io.github.lijinhong11.entityengine.core.skill.BuiltinSkillComponents;
import io.github.lijinhong11.entityengine.core.skill.ConditionRegistry;
import io.github.lijinhong11.entityengine.core.skill.ExternalSkillProvider;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import io.github.lijinhong11.entityengine.core.skill.MechanicRegistry;
import io.github.lijinhong11.entityengine.core.skill.SkillExecutor;
import io.github.lijinhong11.entityengine.core.skill.TargeterRegistry;
import io.github.lijinhong11.entityengine.core.spawner.SpawnerService;
import io.github.lijinhong11.entityengine.core.trigger.TriggerZoneService;
import io.github.lijinhong11.entityengine.core.encounter.EncounterMechanic;
import io.github.lijinhong11.entityengine.core.encounter.EncounterService;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

/** Owns every service and registration belonging to the rewritten core. */
public final class CoreRuntime {
    private final DefinitionRegistry definitions;
    private final SkillExecutor skills;
    private final ManagedMobRuntime managedMobs;
    private final SpawnerService spawners;
    private final SceneService scenes;
    private final EncounterService encounters;
    private final TriggerZoneService triggerZones;
    private final EntityEngineApi api;
    private boolean stopped;

    public CoreRuntime(JavaPlugin plugin, DefinitionRegistry definitions) {
        this(plugin, definitions, ExternalContentProvider.NONE);
    }

    public CoreRuntime(JavaPlugin plugin, DefinitionRegistry definitions, ExternalSkillProvider external) {
        this(plugin, definitions, external instanceof ExternalContentProvider content ? content : ExternalContentProvider.NONE);
    }

    public CoreRuntime(JavaPlugin plugin, DefinitionRegistry definitions, ExternalContentProvider external) {
        Objects.requireNonNull(plugin, "plugin");
        this.definitions = Objects.requireNonNull(definitions, "definitions");

        MechanicRegistry mechanics = new MechanicRegistry();
        TargeterRegistry targeters = new TargeterRegistry();
        ConditionRegistry conditions = new ConditionRegistry();
        SkillExecutor skillExecutor = new SkillExecutor(definitions, plugin, mechanics, targeters, conditions, external);
        ManagedMobRuntime[] mobHolder = new ManagedMobRuntime[1];
        MythicMobPredicate mythicMobs = external instanceof MythicMobPredicate predicate ? predicate : MythicMobPredicate.NONE;
        try {
            if (external != ExternalContentProvider.NONE) external.getClass()
                    .getMethod("register", MechanicRegistry.class, TargeterRegistry.class, ConditionRegistry.class)
                    .invoke(external, mechanics, targeters, conditions);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("Could not register external skill components", exception);
        }
        BuiltinSkillComponents.register(plugin, skillExecutor, mechanics, targeters, conditions,
                entity -> mythicMobs.isActiveMob(entity)
                        || mobHolder[0] != null && mobHolder[0].mobs().mob(entity.getUniqueId()).isPresent(),
                entity -> mythicMobs.mobId(entity).orElseGet(() -> mobHolder[0] == null ? ""
                        : mobHolder[0].mobs().mob(entity.getUniqueId()).map(MobApi.MobView::definitionId).orElse("")));

        ManagedMobRuntime mobRuntime = null;
        SpawnerService spawnerService = null;
        SceneService sceneService = null;
        EncounterService encounterService = null;
        TriggerZoneService triggerZoneService = null;
        try {
            mobRuntime = new ManagedMobRuntime(plugin, definitions, skillExecutor,
                    mechanics, targeters, conditions, null, external);
            mobHolder[0] = mobRuntime;
            sceneService = new SceneService(plugin, definitions, skillExecutor);
            encounterService = new EncounterService(plugin, definitions, mobRuntime.mobs(), skillExecutor, sceneService);
            EncounterMechanic.register(mechanics, mobRuntime.mobs(), encounterService);
            spawnerService = new SpawnerService(plugin, definitions, mobRuntime.mobs(), skillExecutor, external);
            EncounterService finalEncounterService = encounterService;
            spawnerService.encounterStarter((id, mob) -> finalEncounterService.start(id, mob));
            spawnerService.reconcileEncounters();
            triggerZoneService = new TriggerZoneService(plugin, definitions, spawnerService);
        } catch (RuntimeException | LinkageError exception) {
            if (triggerZoneService != null) triggerZoneService.shutdown();
            if (encounterService != null) encounterService.shutdown();
            if (sceneService != null) sceneService.shutdown();
            if (spawnerService != null) spawnerService.shutdown();
            if (mobRuntime != null) mobRuntime.shutdown(false);
            skillExecutor.shutdown();
            throw exception;
        }
        skills = skillExecutor;
        managedMobs = mobRuntime;
        spawners = spawnerService;
        scenes = sceneService;
        encounters = encounterService;
        triggerZones = triggerZoneService;
        api = new CoreEntityEngineApi(definitions, managedMobs.mobs(), skills, spawners, scenes, managedMobs.drops(), encounters, triggerZones);
    }

    public DefinitionRegistry definitions() { return definitions; }
    public SkillExecutor skills() { return skills; }
    public ManagedMobRuntime managedMobs() { return managedMobs; }
    public MobService mobs() { return managedMobs.mobs(); }
    public BossBarService bossBars() { return managedMobs.bossBars(); }
    public DropService drops() { return managedMobs.drops(); }
    public SpawnerService spawners() { return spawners; }
    public SceneService scenes() { return scenes; }
    public EncounterService encounters() { return encounters; }
    public TriggerZoneService triggerZones() { return triggerZones; }
    public EntityEngineApi api() { return api; }

    public void reload(ConfigSnapshot snapshot) {
        if (stopped) throw new IllegalStateException("Core runtime is stopped");
        encounters.stopAll();
        definitions.install(Objects.requireNonNull(snapshot, "snapshot"));
        scenes.reload();
        spawners.reconcile();
        spawners.reconcileEncounters();
        triggerZones.reload();
    }

    public void shutdown() {
        if (stopped) return;
        stopped = true;
        encounters.shutdown();
        triggerZones.shutdown();
        scenes.shutdown();
        spawners.shutdown();
        managedMobs.shutdown(false);
        skills.shutdown();
    }
}
