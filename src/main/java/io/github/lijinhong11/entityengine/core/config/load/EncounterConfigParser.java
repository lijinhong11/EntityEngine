package io.github.lijinhong11.entityengine.core.config.load;

import io.github.lijinhong11.entityengine.core.model.EncounterDefinition;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class EncounterConfigParser {
    EncounterDefinition parse(String id, ValueReader reader) {
        reader.onlyKeys("mob", "join-radius", "leave-radius", "scene-conflict", "phases");
        double join = reader.number("join-radius", 32, 0);
        double leave = reader.number("leave-radius", join, 0);
        if (leave < join) throw ValueReader.fail(reader.path("leave-radius"), "Value must be at least join-radius");
        ValueReader phasesReader = reader.requiredSection("phases");
        ConfigurationSection rawPhases = phasesReader.raw();
        if (rawPhases.getKeys(false).isEmpty()) throw ValueReader.fail(reader.path("phases"), "At least one phase is required");
        List<EncounterDefinition.Phase> phases = new ArrayList<>();
        List<String> phaseIds = List.copyOf(rawPhases.getKeys(false));
        for (int phaseIndex = 0; phaseIndex < phaseIds.size(); phaseIndex++) {
            String phaseId = phaseIds.get(phaseIndex);
            ValueReader phase = phasesReader.section(phaseId);
            phase.onlyKeys("scene", "on-enter-skills", "next");
            List<EncounterDefinition.Criterion> criteria = new ArrayList<>();
            boolean terminal = phaseIndex == phaseIds.size() - 1;
            if (terminal && phase.has("next"))
                throw ValueReader.fail(phase.path("next"), "Terminal phase must not declare next criteria");
            if (phase.has("next")) {
                ValueReader next = phase.section("next");
                next.onlyKeys("any");
                if (!next.has("any")) throw ValueReader.fail(next.path("any"), "Required list is missing");
                List<Map<?, ?>> mappings = next.mappings("any");
                if (mappings.isEmpty()) throw ValueReader.fail(next.path("any"), "At least one criterion is required");
                for (int i = 0; i < mappings.size(); i++) criteria.add(criterion(mappings.get(i), next.path("any") + "[" + i + "]"));
            }
            if (!terminal && criteria.isEmpty())
                throw ValueReader.fail(phase.path("next.any"), "Nonterminal phase requires at least one next.any criterion");
            phases.add(new EncounterDefinition.Phase(phaseId, phase.requiredString("scene"),
                    phase.strings("on-enter-skills"), criteria));
        }
        return new EncounterDefinition(id, reader.requiredString("mob"), join, leave,
                reader.enumValue("scene-conflict", EncounterDefinition.SceneConflict.class,
                        EncounterDefinition.SceneConflict.SKIP), phases);
    }

    private static EncounterDefinition.Criterion criterion(Map<?, ?> mapping, String path) {
        if (mapping.size() != 1) throw ValueReader.fail(path, "Criterion must contain exactly one property");
        Map.Entry<?, ?> entry = mapping.entrySet().iterator().next();
        if (!(entry.getKey() instanceof String key)) throw ValueReader.fail(path, "Criterion key must be a string");
        Object value = entry.getValue();
        return switch (key.toLowerCase(java.util.Locale.ROOT)) {
            case "health-percent-at-most" -> {
                if (!(value instanceof Number number)) throw ValueReader.fail(path + "." + key, "Expected a number");
                double percent = number.doubleValue();
                if (!Double.isFinite(percent) || percent < 0 || percent > 100)
                    throw ValueReader.fail(path + "." + key, "Value must be finite and between 0 and 100");
                yield new EncounterDefinition.HealthPercentAtMost(percent);
            }
            case "after-ticks" -> {
                if (!(value instanceof Number number) || number.doubleValue() != number.longValue() || number.longValue() < 1)
                    throw ValueReader.fail(path + "." + key, "Expected an integer of at least 1");
                yield new EncounterDefinition.AfterTicks(number.longValue());
            }
            case "signal" -> {
                if (!(value instanceof String text) || text.isBlank())
                    throw ValueReader.fail(path + "." + key, "Expected a nonblank string");
                yield new EncounterDefinition.Signal(text);
            }
            default -> throw ValueReader.fail(path + "." + key, "Unknown criterion");
        };
    }
}
