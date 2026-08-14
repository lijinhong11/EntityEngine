package io.github.lijinhong11.entityengine.core.mob;

import io.github.lijinhong11.entityengine.core.bossbar.BossBarService;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.drop.DropService;
import io.github.lijinhong11.entityengine.core.equipment.EquipmentService;
import io.github.lijinhong11.entityengine.core.equipment.ItemResolver;
import io.github.lijinhong11.entityengine.core.skill.ConditionRegistry;
import io.github.lijinhong11.entityengine.core.skill.MechanicRegistry;
import io.github.lijinhong11.entityengine.core.skill.SkillExecutor;
import io.github.lijinhong11.entityengine.core.skill.TargeterRegistry;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import org.bukkit.Bukkit;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;

/** Owns and wires all lifecycle-bound managed mob services. */
public final class ManagedMobRuntime {
    private final MobTracker tracker;
    private final EquipmentService equipment;
    private final DropService drops;
    private final BossBarService bossBars;
    private final TriggerDispatcher triggers;
    private final MobService mobs;
    private final MobEventBridge events;
    private boolean stopped;

    public ManagedMobRuntime(JavaPlugin plugin, DefinitionRegistry definitions, SkillExecutor skills,
                              MechanicRegistry mechanics, TargeterRegistry targeters,
                              ConditionRegistry conditions, ItemResolver itemResolver,
                              ExternalContentProvider external) {
        Objects.requireNonNull(plugin, "plugin");
        Objects.requireNonNull(definitions, "definitions");
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("ManagedMobRuntime must be created on the server thread");
        tracker = new MobTracker(plugin, definitions);
        equipment = new EquipmentService(itemResolver);
        bossBars = new BossBarService(plugin);
        triggers = new TriggerDispatcher(skills, targeters, conditions);
        mobs = new MobService(plugin, definitions, tracker, equipment, bossBars, triggers, external);
        drops = new DropService(definitions, itemResolver, plugin, external);
        events = new MobEventBridge(mobs, tracker, triggers, drops);
        MobSkillComponents.register(mechanics, mobs, equipment, bossBars);
        drops.registerMechanic(mechanics, entity -> tracker.byEntity(entity.getUniqueId()).orElse(null));
        plugin.getServer().getPluginManager().registerEvents(events, plugin);
        mobs.recoverLoadedMobs();
    }

    public MobService mobs() { return mobs; }
    public MobTracker tracker() { return tracker; }
    public EquipmentService equipment() { return equipment; }
    public DropService drops() { return drops; }
    public BossBarService bossBars() { return bossBars; }
    public TriggerDispatcher triggers() { return triggers; }

    public void shutdown(boolean despawnMobs) {
        if (stopped) return;
        stopped = true;
        HandlerList.unregisterAll(events);
        mobs.shutdown(despawnMobs);
    }
}
