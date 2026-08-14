package io.github.lijinhong11.entityengine.core.config.load;

import io.github.lijinhong11.entityengine.core.config.SkillLineParser;
import io.github.lijinhong11.entityengine.core.model.ConditionCall;
import io.github.lijinhong11.entityengine.core.model.SpawnerDefinition;

import java.util.ArrayList;
import java.util.List;

final class SpawnerConfigParser {
    private final SkillLineParser lines;

    SpawnerConfigParser(SkillLineParser lines) {
        this.lines = lines;
    }

    SpawnerDefinition parse(String id, ValueReader reader) {
        reader.onlyKeys("mob", "world", "location", "radius", "amount", "max-mobs", "cooldown",
                "activation-range", "leash-range", "warmup", "conditions", "on-spawn-skills", "encounter");
        String mob = reader.requiredString("mob");
        String world = reader.requiredString("world");
        double[] location = location(reader.requiredString("location"), reader.path("location"));
        List<ConditionCall> conditions = new ArrayList<>();
        List<String> conditionLines = reader.strings("conditions");
        for (int i = 0; i < conditionLines.size(); i++) {
            String source = conditionLines.get(i);
            boolean negated = source.startsWith("!");
            try {
                SkillLineParser.Call call = lines.parseCall(source.substring(negated ? 1 : 0));
                conditions.add(new ConditionCall(call.name(), call.args(), negated));
            } catch (IllegalArgumentException exception) {
                throw ValueReader.fail(reader.path("conditions") + "[" + i + "]", exception.getMessage());
            }
        }
        return new SpawnerDefinition(id, mob, world, location[0], location[1], location[2],
                (float) location[3], (float) location[4], reader.number("radius", 0, 0),
                reader.integer("amount", 1, 1), reader.integer("max-mobs", 0, 0),
                reader.integer("cooldown", 0, 0), reader.integer("warmup", 0, 0),
                reader.number("activation-range", 32, 0), reader.number("leash-range", 32, 0),
                conditions, reader.strings("on-spawn-skills"), reader.string("encounter", null));
    }

    private static double[] location(String value, String path) {
        String[] parts = value.split(",", -1);
        if (parts.length != 3 && parts.length != 5) throw ValueReader.fail(path, "Expected x,y,z[,yaw,pitch]");
        double[] result = new double[5];
        try {
            for (int i = 0; i < parts.length; i++) {
                result[i] = Double.parseDouble(parts[i].trim());
                if (!Double.isFinite(result[i])) throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            throw ValueReader.fail(path, "Location components must be finite numbers");
        }
        return result;
    }
}
