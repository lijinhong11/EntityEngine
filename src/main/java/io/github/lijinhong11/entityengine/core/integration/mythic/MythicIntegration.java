package io.github.lijinhong11.entityengine.core.integration.mythic;

import io.github.lijinhong11.entityengine.core.skill.ExternalSkillProvider;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.lang.reflect.Constructor;
import java.util.logging.Level;

/** Reflective boundary that keeps MythicMobs types out of the plugin lifecycle class. */
public final class MythicIntegration {
    private static final String REGISTRATION_CLASS =
            "io.github.lijinhong11.entityengine.core.integration.mythic.MythicComponentRegistration";
    private static final String BRIDGE_CLASS =
            "io.github.lijinhong11.entityengine.core.integration.mythic.MythicBridge";

    private MythicIntegration() { }

    public static Object registerComponentsEarly(JavaPlugin plugin) {
        Plugin mythic = plugin.getServer().getPluginManager().getPlugin("MythicMobs");
        if (mythic == null) return null;
        try {
            Class<?> type = Class.forName(REGISTRATION_CLASS, true, plugin.getClass().getClassLoader());
            Object registration = type.getConstructor(JavaPlugin.class).newInstance(plugin);
            plugin.getLogger().info("MythicMobs skill components registered early");
            return registration;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not register MythicMobs skill components during load", exception);
            return null;
        }
    }

    public static ExternalContentProvider discover(JavaPlugin plugin, Object earlyRegistration) {
        Plugin mythic = plugin.getServer().getPluginManager().getPlugin("MythicMobs");
        if (mythic == null || !mythic.isEnabled()) {
            plugin.getLogger().info("MythicMobs not installed; compatibility disabled");
            return ExternalContentProvider.NONE;
        }
        try {
            Class<?> type = Class.forName(BRIDGE_CLASS, true, plugin.getClass().getClassLoader());
            Constructor<?> constructor = type.getConstructor(JavaPlugin.class, Object.class);
            Object bridge = constructor.newInstance(plugin, earlyRegistration);
            if (!Boolean.TRUE.equals(type.getMethod("isAvailable").invoke(bridge))) {
                plugin.getLogger().info("MythicMobs not installed; compatibility disabled");
                return ExternalContentProvider.NONE;
            }
            plugin.getLogger().info("MythicMobs compatibility enabled (5.13.0 API)");
            return (ExternalContentProvider) bridge;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            plugin.getLogger().log(Level.WARNING,
                    "Could not enable MythicMobs compatibility; compatibility disabled", exception);
            return ExternalContentProvider.NONE;
        }
    }

    public static void unregisterComponents(JavaPlugin plugin, Object registration) {
        if (registration == null) return;
        try {
            registration.getClass().getMethod("close").invoke(registration);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError exception) {
            plugin.getLogger().log(Level.WARNING, "Could not unregister MythicMobs skill components", exception);
        }
    }
}
