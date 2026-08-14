package io.github.lijinhong11.entityengine.core.model;

import org.bukkit.entity.EntityType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public record SceneDefinition(
        String id, Mode mode, double distance, boolean followView, boolean freezePlayer,
        Map<String, SceneEntityDefinition> entities
) {
    public SceneDefinition {
        id = SkillDefinition.required(id, "id");
        Objects.requireNonNull(mode, "mode");
        if (!Double.isFinite(distance) || distance < 0) throw new IllegalArgumentException("Distance must be finite and nonnegative");
        entities = orderedEntities(entities);
    }

    public enum Mode { WORLD, UI }
    public enum ClickType { RIGHT, LEFT }

    public record SceneEntityDefinition(
            String id, EntityType type, Vector offset, float yaw, float pitch,
            boolean facePlayer, boolean move, String name, boolean invisible,
            Map<String, Object> properties, Map<ClickType, List<SceneActionCall>> actions,
            List<SceneBehaviorDefinition> behaviors
    ) {
        public SceneEntityDefinition {
            id = SkillDefinition.required(id, "id");
            Objects.requireNonNull(type, "type");
            offset = Objects.requireNonNull(offset, "offset").clone();
            if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) throw new IllegalArgumentException("Yaw and pitch must be finite");
            properties = immutableObjectMap(properties);
            actions = immutableActions(actions);
            behaviors = List.copyOf(Objects.requireNonNull(behaviors, "behaviors"));
        }

        @Override
        public Vector offset() {
            return offset.clone();
        }

        @Override
        public Map<String, Object> properties() {
            return immutableObjectMap(properties);
        }
    }

    public record SceneActionCall(String name, Map<String, String> args) {
        public SceneActionCall {
            name = MechanicCall.normalizeName(name);
            args = MechanicCall.immutableArgs(args);
        }
    }

    public record SceneBehaviorDefinition(
            String trigger, Map<String, String> args, List<SceneActionCall> actions
    ) {
        public SceneBehaviorDefinition {
            trigger = MechanicCall.normalizeName(trigger);
            args = MechanicCall.immutableArgs(args);
            actions = List.copyOf(Objects.requireNonNull(actions, "actions"));
        }
    }

    private static Map<String, SceneEntityDefinition> orderedEntities(Map<String, SceneEntityDefinition> source) {
        Objects.requireNonNull(source, "entities");
        Map<String, SceneEntityDefinition> copy = new LinkedHashMap<>();
        source.forEach((id, entity) -> {
            String key = SkillDefinition.required(id, "entity id").toLowerCase(Locale.ROOT);
            if (copy.putIfAbsent(key, Objects.requireNonNull(entity, "entity")) != null) {
                throw new IllegalArgumentException("Duplicate case-insensitive scene entity id: " + id);
            }
        });
        return Collections.unmodifiableMap(copy);
    }

    private static Map<ClickType, List<SceneActionCall>> immutableActions(Map<ClickType, List<SceneActionCall>> source) {
        Objects.requireNonNull(source, "actions");
        Map<ClickType, List<SceneActionCall>> copy = new LinkedHashMap<>();
        source.forEach((type, calls) -> copy.put(Objects.requireNonNull(type, "click type"), List.copyOf(calls)));
        return Collections.unmodifiableMap(copy);
    }

    private static Map<String, Object> immutableObjectMap(Map<String, Object> source) {
        Objects.requireNonNull(source, "properties");
        Map<String, Object> copy = new LinkedHashMap<>();
        source.forEach((key, value) -> copy.put(Objects.requireNonNull(key, "property key"), freeze(value)));
        return Collections.unmodifiableMap(copy);
    }

    private static Object freeze(Object value) {
        Objects.requireNonNull(value, "property value");
        if (value instanceof Vector vector) return vector.clone();
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> copy = new LinkedHashMap<>();
            map.forEach((key, item) -> copy.put(Objects.requireNonNull(key), freeze(item)));
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?> list) {
            List<Object> copy = new ArrayList<>(list.size());
            list.forEach(item -> copy.add(freeze(item)));
            return Collections.unmodifiableList(copy);
        }
        return value;
    }
}
