package io.github.lijinhong11.entityengine.core.config.load;

import io.github.lijinhong11.entityengine.core.config.SkillLineParser;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import io.github.lijinhong11.entityengine.core.util.MinecraftColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class SceneConfigParser {
    private static final Set<String> BOOLEAN_PROPERTIES = Set.of(
            "ai", "invincible", "text-shadow", "see-through", "default-background",
            "small", "arms", "no-base-plate", "marker", "immovable");
    private static final Set<String> NUMBER_PROPERTIES = Set.of(
            "view-range", "shadow-radius", "shadow-strength", "glow-color", "line-width",
            "text-opacity", "frame-rotation", "interact-width", "interact-height");
    private static final Set<String> STRING_PROPERTIES = Set.of(
            "text", "block", "profile", "description");
    private static final Set<String> DISPLAY_PROPERTIES = Set.of(
            "billboard", "translation", "scale", "brightness", "view-range", "shadow-radius",
            "shadow-strength", "glow-color");
    private final SkillLineParser lines;

    SceneConfigParser(SkillLineParser lines) {
        this.lines = lines;
    }

    SceneDefinition parse(String id, ValueReader reader) {
        reader.onlyKeys("mode", "distance", "follow-view", "freeze-player", "entities");
        SceneDefinition.Mode mode = reader.enumValue("mode", SceneDefinition.Mode.class, SceneDefinition.Mode.WORLD);
        ValueReader entitiesReader = reader.requiredSection("entities");
        Map<String, SceneDefinition.SceneEntityDefinition> entities = new LinkedHashMap<>();
        for (String entityId : entitiesReader.raw().getKeys(false)) {
            String entityPath = entitiesReader.path(entityId);
            ConfigurationSection section = entitiesReader.raw().getConfigurationSection(entityId);
            if (section == null) throw ValueReader.fail(entityPath, "Expected an entity mapping");
            String normalized = entityId.toLowerCase(Locale.ROOT);
            if (entities.containsKey(normalized)) throw ValueReader.fail(entityPath, "Duplicate case-insensitive entity ID: " + entityId);
            entities.put(normalized, entity(entityId, new ValueReader(section, entityPath)));
        }
        return new SceneDefinition(id, mode, reader.number("distance", 4, 0), reader.bool("follow-view", false),
                reader.bool("freeze-player", false), entities);
    }

    private SceneDefinition.SceneEntityDefinition entity(String id, ValueReader reader) {
        reader.onlyKeys("type", "offset", "yaw", "pitch", "face-player", "move", "name", "invisible",
                "properties", "actions", "behaviors");
        EntityType type = reader.enumValue("type", EntityType.class, null);
        if (type == null) throw ValueReader.fail(reader.path("type"), "Required value is missing");
        Vector offset = reader.has("offset") ? offset(reader.raw("offset"), reader.path("offset")) : new Vector();
        Map<String, Object> properties = reader.has("properties") ? properties(type, reader.section("properties")) : Map.of();
        Map<SceneDefinition.ClickType, List<SceneDefinition.SceneActionCall>> actions = new EnumMap<>(SceneDefinition.ClickType.class);
        if (reader.has("actions")) {
            ValueReader actionReader = reader.section("actions");
            actionReader.onlyKeys("right-click", "left-click");
            actions.put(SceneDefinition.ClickType.RIGHT, actions(actionReader.strings("right-click"), actionReader.path("right-click")));
            actions.put(SceneDefinition.ClickType.LEFT, actions(actionReader.strings("left-click"), actionReader.path("left-click")));
        }
        List<SceneDefinition.SceneBehaviorDefinition> behaviors = new ArrayList<>();
        List<Map<?, ?>> behaviorMaps = reader.mappings("behaviors");
        for (int i = 0; i < behaviorMaps.size(); i++) {
            String path = reader.path("behaviors") + "[" + i + "]";
            ValueReader behavior = ValueReader.mapping(behaviorMaps.get(i), path);
            behavior.onlyKeys("trigger", "actions");
            SkillLineParser.Call trigger;
            try { trigger = lines.parseCall(behavior.requiredString("trigger")); }
            catch (IllegalArgumentException exception) { throw ValueReader.fail(behavior.path("trigger"), exception.getMessage()); }
            behaviors.add(new SceneDefinition.SceneBehaviorDefinition(trigger.name(), trigger.args(),
                    actions(behavior.strings("actions"), behavior.path("actions"))));
        }
        return new SceneDefinition.SceneEntityDefinition(id, type, offset, reader.floating("yaw", 0),
                reader.floating("pitch", 0), reader.bool("face-player", true), reader.bool("move", false),
                reader.string("name", ""), reader.bool("invisible", false), properties, actions, behaviors);
    }

    private List<SceneDefinition.SceneActionCall> actions(List<String> sources, String path) {
        List<SceneDefinition.SceneActionCall> result = new ArrayList<>();
        for (int i = 0; i < sources.size(); i++) {
            try {
                SkillLineParser.Call call = lines.parseCall(sources.get(i));
                result.add(new SceneDefinition.SceneActionCall(call.name(), call.args()));
            } catch (IllegalArgumentException exception) {
                throw ValueReader.fail(path + "[" + i + "]", exception.getMessage());
            }
        }
        return result;
    }

    private static Vector offset(Object raw, String path) {
        if (raw instanceof String value) {
            String[] parts = value.split(",", -1);
            if (parts.length != 3) throw ValueReader.fail(path, "Expected x,y,z");
            try {
                Vector result = new Vector(Double.parseDouble(parts[0].trim()), Double.parseDouble(parts[1].trim()),
                        Double.parseDouble(parts[2].trim()));
                if (!Double.isFinite(result.getX()) || !Double.isFinite(result.getY())
                        || !Double.isFinite(result.getZ())) throw new NumberFormatException();
                return result;
            } catch (NumberFormatException exception) {
                throw ValueReader.fail(path, "Offset components must be finite numbers");
            }
        }
        if (raw instanceof ConfigurationSection section) {
            ValueReader value = new ValueReader(section, path);
            value.onlyKeys("x", "y", "z");
            if (!value.has("x") || !value.has("y") || !value.has("z")) throw ValueReader.fail(path, "Offset mapping requires x, y, and z");
            return new Vector(value.number("x", 0, -Double.MAX_VALUE), value.number("y", 0, -Double.MAX_VALUE),
                    value.number("z", 0, -Double.MAX_VALUE));
        }
        throw ValueReader.fail(path, "Expected x,y,z string or x/y/z mapping");
    }

    private static Map<String, Object> properties(EntityType type, ValueReader reader) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : reader.raw().getKeys(false)) {
            String normalized = key.toLowerCase(Locale.ROOT);
            Object value = plain(reader.raw().get(key), reader.path(normalized));
            validateProperty(type, normalized, value, reader.path(normalized));
            result.put(normalized, value);
        }
        return result;
    }

    private static void validateProperty(EntityType type, String key, Object value, String path) {
        String entity = type.name();
        boolean display = entity.endsWith("_DISPLAY");
        boolean allowed = key.equals("ai") || key.equals("invincible")
                || display && DISPLAY_PROPERTIES.contains(key)
                || entity.equals("ITEM_DISPLAY") && Set.of("item", "item-display").contains(key)
                || entity.equals("TEXT_DISPLAY") && Set.of("text", "alignment", "line-width", "background", "text-opacity", "text-shadow", "see-through", "default-background").contains(key)
                || entity.equals("BLOCK_DISPLAY") && key.equals("block")
                || Set.of("ITEM_FRAME", "GLOW_ITEM_FRAME").contains(entity) && Set.of("item", "facing", "frame-rotation").contains(key)
                || entity.equals("INTERACTION") && Set.of("interact-width", "interact-height").contains(key)
                || entity.equals("ARMOR_STAND") && Set.of("small", "arms", "no-base-plate", "marker", "pose").contains(key)
                || entity.equals("MANNEQUIN") && Set.of("profile", "posture", "main-hand", "hidden-layers", "description", "immovable").contains(key);
        if (!allowed) throw ValueReader.fail(path, "Unknown property");
        if (BOOLEAN_PROPERTIES.contains(key) && !(value instanceof Boolean)) throw ValueReader.fail(path, "Expected a boolean");
        if (NUMBER_PROPERTIES.contains(key) && (!(value instanceof Number number) || !Double.isFinite(number.doubleValue()))) {
            throw ValueReader.fail(path, "Expected a finite number");
        }
        if (key.equals("background")) {
            try {
                MinecraftColor.parse(value);
            } catch (IllegalArgumentException exception) {
                throw ValueReader.fail(path, exception.getMessage());
            }
        }
        if (STRING_PROPERTIES.contains(key) && (!(value instanceof String text) || text.isBlank())) throw ValueReader.fail(path, "Expected a nonblank string");
        if (Set.of("billboard", "item-display", "alignment", "facing", "posture", "main-hand").contains(key)
                && (!(value instanceof String text) || text.isBlank())) throw ValueReader.fail(path, "Expected a nonblank enum name");
        if (Set.of("translation", "scale").contains(key)) validateVector(value, path);
        if (key.equals("brightness")) validateBrightness(value, path);
        if (key.equals("pose") && !(value instanceof Map<?, ?>)) throw ValueReader.fail(path, "Expected a pose mapping");
        if (key.equals("hidden-layers") && !(value instanceof List<?> list && list.stream().allMatch(String.class::isInstance))) {
            throw ValueReader.fail(path, "Expected a list of strings");
        }
        if (key.equals("item") && !(value instanceof String) && !(value instanceof Map<?, ?>)) throw ValueReader.fail(path, "Expected an item string or mapping");
    }

    private static void validateVector(Object value, String path) {
        if (!(value instanceof Map<?, ?> map) || !map.keySet().equals(Set.of("x", "y", "z"))
                || map.values().stream().anyMatch(item -> !(item instanceof Number number) || !Double.isFinite(number.doubleValue()))) {
            throw ValueReader.fail(path, "Expected a finite x/y/z mapping");
        }
    }

    private static void validateBrightness(Object value, String path) {
        if (!(value instanceof Map<?, ?> map) || !map.keySet().equals(Set.of("block", "sky"))) throw ValueReader.fail(path, "Expected block/sky mapping");
        for (Object item : map.values()) {
            if (!(item instanceof Number number) || number.intValue() != number.doubleValue() || number.intValue() < 0 || number.intValue() > 15) {
                throw ValueReader.fail(path, "Brightness values must be integers from 0 to 15");
            }
        }
    }

    private static Object plain(Object value, String path) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (String key : section.getKeys(false)) {
                String normalized = key.toLowerCase(Locale.ROOT);
                if (result.containsKey(normalized)) throw ValueReader.fail(path + "." + normalized, "Duplicate property differing only by case");
                result.put(normalized, plain(section.get(key), path + "." + normalized));
            }
            return result;
        }
        if (value instanceof List<?> list) {
            List<Object> result = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) result.add(plain(list.get(i), path + "[" + i + "]"));
            return result;
        }
        if (value == null) throw ValueReader.fail(path, "Property values must not be null");
        return value;
    }
}
