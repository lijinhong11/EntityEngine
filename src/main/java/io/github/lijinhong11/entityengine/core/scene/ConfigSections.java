package io.github.lijinhong11.entityengine.core.scene;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.Map;

final class ConfigSections {
    private ConfigSections() {
    }

    static ConfigurationSection fromMap(Map<?, ?> map) {
        YamlConfiguration root = new YamlConfiguration();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            setValue(root, String.valueOf(entry.getKey()), entry.getValue());
        }
        return root;
    }

    private static void setValue(ConfigurationSection section, String key, Object value) {
        if (value instanceof Map<?, ?> nested) {
            ConfigurationSection child = section.createSection(key);
            for (Map.Entry<?, ?> entry : nested.entrySet()) {
                setValue(child, String.valueOf(entry.getKey()), entry.getValue());
            }
        } else {
            section.set(key, value);
        }
    }
}
