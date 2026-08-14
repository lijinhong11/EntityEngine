package io.github.lijinhong11.entityengine.core.integration.mythic;

import io.github.lijinhong11.entityengine.core.integration.mythic.mechanics.EntityEngineSkillMechanic;
import io.github.lijinhong11.entityengine.core.integration.mythic.mechanics.EntityEngineSummonMechanic;
import io.github.lijinhong11.entityengine.core.integration.mythic.mechanics.EntityEngineDropMechanic;
import io.github.lijinhong11.entityengine.core.integration.mythic.mechanics.EntityEngineTriggerSpawnerMechanic;
import io.github.lijinhong11.entityengine.core.integration.mythic.components.EntityEngineMechanic;
import io.github.lijinhong11.entityengine.core.integration.mythic.components.EntityEngineTargeter;
import io.github.lijinhong11.entityengine.core.integration.mythic.components.EntityEngineCondition;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import io.lumine.mythic.bukkit.events.MythicTargeterLoadEvent;
import io.lumine.mythic.bukkit.events.MythicConditionLoadEvent;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.RegisteredListener;
import org.bukkit.plugin.java.JavaPlugin;

/** Early official event hook used because CustomComponentRegistry is not onLoad-safe on Paper. */
public final class MythicComponentRegistration implements AutoCloseable {
    private final RegisteredListener listener;
    private final RegisteredListener targeterListener;
    private final RegisteredListener conditionListener;

    public MythicComponentRegistration(JavaPlugin plugin) {
        Listener owner = new Listener() { };
        listener = new RegisteredListener(owner, (ignored, event) -> {
            MythicMechanicLoadEvent load = (MythicMechanicLoadEvent) event;
            if ("ee:skill".equalsIgnoreCase(load.getMechanicName())) {
                load.register(new EntityEngineSkillMechanic(load));
            } else if ("ee:mob".equalsIgnoreCase(load.getMechanicName())) {
                load.register(new EntityEngineSummonMechanic(load));
            } else if ("ee:drop".equalsIgnoreCase(load.getMechanicName())) {
                load.register(new EntityEngineDropMechanic(load));
            } else if ("ee:spawner".equalsIgnoreCase(load.getMechanicName())) {
                load.register(new EntityEngineTriggerSpawnerMechanic(load));
            } else if ("ee:mechanic".equalsIgnoreCase(load.getMechanicName())) {
                load.register(new EntityEngineMechanic(load));
            }
        }, EventPriority.NORMAL, plugin, false);
        // PluginManager rejects disabled listener owners during onLoad; HandlerList is Bukkit's earliest supported hook.
        MythicMechanicLoadEvent.getHandlerList().register(listener);
        targeterListener = new RegisteredListener(owner, (ignored, event) -> {
            MythicTargeterLoadEvent load = (MythicTargeterLoadEvent) event;
            if ("ee:targeter".equalsIgnoreCase(load.getTargeterName())) load.register(new EntityEngineTargeter(load));
        }, EventPriority.NORMAL, plugin, false);
        conditionListener = new RegisteredListener(owner, (ignored, event) -> {
            MythicConditionLoadEvent load = (MythicConditionLoadEvent) event;
            if ("ee:condition".equalsIgnoreCase(load.getConditionName())) load.register(new EntityEngineCondition(load));
        }, EventPriority.NORMAL, plugin, false);
        MythicTargeterLoadEvent.getHandlerList().register(targeterListener);
        MythicConditionLoadEvent.getHandlerList().register(conditionListener);
    }

    @Override public void close() {
        MythicMechanicLoadEvent.getHandlerList().unregister(listener);
        MythicTargeterLoadEvent.getHandlerList().unregister(targeterListener);
        MythicConditionLoadEvent.getHandlerList().unregister(conditionListener);
    }
}
