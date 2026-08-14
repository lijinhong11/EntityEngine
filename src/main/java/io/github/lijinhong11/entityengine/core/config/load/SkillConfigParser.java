package io.github.lijinhong11.entityengine.core.config.load;

import io.github.lijinhong11.entityengine.core.config.SkillLineParser;
import io.github.lijinhong11.entityengine.core.model.ConditionCall;
import io.github.lijinhong11.entityengine.core.model.SkillDefinition;
import io.github.lijinhong11.entityengine.core.model.SkillEntry;

import java.util.ArrayList;
import java.util.List;

final class SkillConfigParser {
    private final SkillLineParser lines;

    SkillConfigParser(SkillLineParser lines) {
        this.lines = lines;
    }

    SkillDefinition parse(String id, ValueReader reader) {
        reader.onlyKeys("cooldown", "conditions", "skills");
        int cooldown = reader.integer("cooldown", 0, 0);
        List<ConditionCall> conditions = new ArrayList<>();
        List<String> conditionLines = reader.strings("conditions");
        for (int i = 0; i < conditionLines.size(); i++) {
            String source = conditionLines.get(i);
            boolean negated = source.startsWith("!");
            try {
                SkillLineParser.Call call = lines.parseCall(source.substring(negated ? 1 : 0));
                conditions.add(new ConditionCall(call.name(), call.args(), negated, source.substring(negated ? 1 : 0)));
            } catch (IllegalArgumentException exception) {
                throw ValueReader.fail(reader.path("conditions") + "[" + i + "]", exception.getMessage());
            }
        }

        List<SkillEntry> entries = new ArrayList<>();
        List<String> skillLines = reader.strings("skills");
        for (int i = 0; i < skillLines.size(); i++) {
            String path = reader.path("skills") + "[" + i + "]";
            try {
                SkillLineParser.ParsedSkillLine parsed = lines.parse(skillLines.get(i));
                if (parsed.trigger().isPresent()) throw new IllegalArgumentException("Triggers are forbidden in standalone skills");
                int delay = 0;
                if (parsed.mechanic().name().equalsIgnoreCase("delay")
                        || parsed.mechanic().name().equalsIgnoreCase("ee:delay")) {
                    String ticks = parsed.mechanic().args().get("ticks");
                    if (ticks == null) throw new IllegalArgumentException("delay requires ticks=N");
                    delay = Integer.parseInt(ticks);
                    if (delay < 0) throw new IllegalArgumentException("Delay must be nonnegative");
                }
                entries.add(new SkillEntry(parsed.mechanic(), parsed.targeter(), parsed.conditions(), parsed.chance(), delay));
            } catch (NumberFormatException exception) {
                throw ValueReader.fail(path, "Invalid delay ticks");
            } catch (IllegalArgumentException exception) {
                throw ValueReader.fail(path, exception.getMessage());
            }
        }
        return new SkillDefinition(id, cooldown, conditions, entries);
    }
}
