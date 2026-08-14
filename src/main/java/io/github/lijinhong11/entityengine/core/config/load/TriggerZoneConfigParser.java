package io.github.lijinhong11.entityengine.core.config.load;

import io.github.lijinhong11.entityengine.core.api.TriggerZoneApi;
import io.github.lijinhong11.entityengine.core.model.TriggerZoneDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class TriggerZoneConfigParser {
    TriggerZoneDefinition parse(String id, ValueReader reader) {
        if (!id.matches("[A-Za-z0-9][A-Za-z0-9_-]*")) {
            throw ValueReader.fail(reader.path(""), "Trigger zone IDs must be unqualified and contain only letters, digits, underscores, or hyphens");
        }
        lowerKebabKeys(reader);
        reader.onlyKeys("type", "world", "point", "radius", "min", "max", "policy", "on-enter", "on-exit");
        Type type = reader.enumValue("type", Type.class, null);
        if (type == null) throw ValueReader.fail(reader.path("type"), "Required value is missing");
        TriggerZoneApi.TriggerPolicy policy = reader.enumValue("policy", TriggerZoneApi.TriggerPolicy.class,
                TriggerZoneApi.TriggerPolicy.OCCUPANCY);
        TriggerZoneApi.ZoneActions actions = new TriggerZoneApi.ZoneActions(
                actions(reader, "on-enter"), actions(reader, "on-exit"));
        TriggerZoneApi.ZoneSpec spec;
        if (type == Type.POINT) {
            if (reader.has("min") || reader.has("max")) {
                throw ValueReader.fail(reader.path(reader.has("min") ? "min" : "max"), "POINT zones forbid min and max");
            }
            String world = reader.requiredString("world");
            double[] point = coordinates(reader.requiredString("point"), reader.path("point"));
            double radius = reader.number("radius", Double.NaN, 0);
            if (!reader.has("radius") || radius <= 0) {
                throw ValueReader.fail(reader.path("radius"), "Value must be finite and greater than 0");
            }
            spec = new TriggerZoneApi.PointRadius(world, point[0], point[1], point[2], radius, policy, actions);
        } else {
            if (reader.has("point") || reader.has("radius")) {
                throw ValueReader.fail(reader.path(reader.has("point") ? "point" : "radius"), "CUBOID zones forbid point and radius");
            }
            String world = reader.requiredString("world");
            double[] min = coordinates(reader.requiredString("min"), reader.path("min"));
            double[] max = coordinates(reader.requiredString("max"), reader.path("max"));
            spec = new TriggerZoneApi.Cuboid(world, min[0], min[1], min[2], max[0], max[1], max[2], policy, actions);
        }
        return new TriggerZoneDefinition(id, spec);
    }

    private static List<TriggerZoneApi.SpawnerAction> actions(ValueReader reader, String key) {
        List<Map<?, ?>> mappings = reader.mappings(key);
        List<TriggerZoneApi.SpawnerAction> result = new ArrayList<>(mappings.size());
        for (int i = 0; i < mappings.size(); i++) {
            ValueReader action = ValueReader.mapping(mappings.get(i), reader.path(key) + "[" + i + "]");
            lowerKebabKeys(action);
            action.onlyKeys("spawner", "action");
            String spawner = action.requiredString("spawner");
            if (!action.has("action")) throw ValueReader.fail(action.path("action"), "Required value is missing");
            result.add(new TriggerZoneApi.SpawnerAction(spawner,
                    action.enumValue("action", TriggerZoneApi.SpawnerActionType.class, null)));
        }
        return List.copyOf(result);
    }

    private static double[] coordinates(String value, String path) {
        String[] parts = value.split(",", -1);
        if (parts.length != 3) throw ValueReader.fail(path, "Expected exactly x,y,z");
        double[] result = new double[3];
        try {
            for (int i = 0; i < parts.length; i++) {
                result[i] = Double.parseDouble(parts[i].trim());
                if (!Double.isFinite(result[i])) throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            throw ValueReader.fail(path, "Coordinate components must be finite numbers");
        }
        return result;
    }

    private static void lowerKebabKeys(ValueReader reader) {
        for (String key : reader.raw().getKeys(false)) {
            if (!key.equals(key.toLowerCase(Locale.ROOT)) || !key.matches("[a-z][a-z0-9]*(?:-[a-z0-9]+)*")) {
                throw ValueReader.fail(reader.path(key), "Property names must use lower-kebab-case");
            }
        }
    }

    private enum Type { POINT, CUBOID }
}
