package io.github.lijinhong11.entityengine.core.scene;

import io.github.lijinhong11.mittellib.item.MittelItem;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

final class ScenePropertyReader {
    private final Map<String, Object> values;
    private final String entityId;
    private final Logger logger;

    ScenePropertyReader(Map<String, Object> values, String entityId, Logger logger) {
        this.values = values;
        this.entityId = entityId;
        this.logger = logger;
    }

    Object raw(String key) {
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) return entry.getValue();
        }
        return null;
    }

    String string(String key) {
        Object value = raw(key);
        return value instanceof String text && !text.isBlank() ? text : null;
    }

    boolean bool(String key, boolean fallback) {
        Object value = raw(key);
        if (value == null) return fallback;
        if (value instanceof Boolean bool) return bool;
        warn(key, "boolean");
        return fallback;
    }

    int integer(String key, int fallback) {
        Object value = raw(key);
        if (value == null) return fallback;
        if (value instanceof Number number && Double.isFinite(number.doubleValue())) return number.intValue();
        warn(key, "number");
        return fallback;
    }

    double number(String key, double fallback) {
        Object value = raw(key);
        if (value == null) return fallback;
        if (value instanceof Number number && Double.isFinite(number.doubleValue())) return number.doubleValue();
        warn(key, "number");
        return fallback;
    }

    Vector vector(String key) {
        Object value = raw(key);
        if (!(value instanceof Map<?, ?> map)) return null;
        Double x = component(map, "X");
        Double y = component(map, "Y");
        Double z = component(map, "Z");
        if (x == null || y == null || z == null) {
            warn(key, "finite X/Y/Z mapping");
            return null;
        }
        return new Vector(x, y, z);
    }

    int[] brightness() {
        Object value = raw("Brightness");
        if (!(value instanceof Map<?, ?> map)) return null;
        Double block = component(map, "Block");
        Double sky = component(map, "Sky");
        if (block == null || sky == null) return null;
        return new int[]{Math.clamp(block.intValue(), 0, 15), Math.clamp(sky.intValue(), 0, 15)};
    }

    List<String> strings(String key) {
        Object value = raw(key);
        if (!(value instanceof List<?> list)) return List.of();
        return list.stream().filter(String.class::isInstance).map(String.class::cast).toList();
    }

    Optional<ItemStack> item(String key) {
        Object value = raw(key);
        if (value instanceof String material) {
            try {
                return Optional.of(new ItemStack(org.bukkit.Material.valueOf(material.toUpperCase(Locale.ROOT))));
            } catch (IllegalArgumentException exception) {
                warn(key, "item material or MittelItem mapping");
                return Optional.empty();
            }
        }
        if (value instanceof Map<?, ?> map) {
            try {
                return Optional.of(MittelItem.readFromSection(ConfigSections.fromMap(map)).get());
            } catch (Exception exception) {
                logger.warning("Invalid scene property " + key + " on entity " + entityId + ": " + exception.getMessage());
            }
        }
        return Optional.empty();
    }

    Optional<org.bukkit.block.data.BlockData> block(String key) {
        String value = string(key);
        if (value == null) return Optional.empty();
        try {
            return Optional.of(Bukkit.createBlockData(value));
        } catch (IllegalArgumentException exception) {
            warn(key, "block data");
            return Optional.empty();
        }
    }

    private static Double component(Map<?, ?> map, String key) {
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (String.valueOf(entry.getKey()).equalsIgnoreCase(key) && entry.getValue() instanceof Number number
                    && Double.isFinite(number.doubleValue())) return number.doubleValue();
        }
        return null;
    }

    void warn(String key, String expected) {
        logger.warning("Invalid scene property " + key + " on entity " + entityId + "; expected " + expected);
    }
}
