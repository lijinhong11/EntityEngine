package io.github.lijinhong11.entityengine.core.model;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public record EncounterDefinition(
        String id, String mobId, double joinRadius, double leaveRadius,
        SceneConflict sceneConflict, List<Phase> phases
) {
    public EncounterDefinition {
        id = SkillDefinition.required(id, "id");
        mobId = SkillDefinition.required(mobId, "mobId");
        finiteNonnegative(joinRadius, "joinRadius");
        finiteNonnegative(leaveRadius, "leaveRadius");
        if (leaveRadius < joinRadius) throw new IllegalArgumentException("leaveRadius must be at least joinRadius");
        Objects.requireNonNull(sceneConflict, "sceneConflict");
        phases = List.copyOf(Objects.requireNonNull(phases, "phases"));
        if (phases.isEmpty()) throw new IllegalArgumentException("Encounter must have at least one phase");
        Map<String, Phase> unique = new LinkedHashMap<>();
        for (Phase phase : phases) {
            String key = phase.id().toLowerCase(Locale.ROOT);
            if (unique.putIfAbsent(key, phase) != null) {
                throw new IllegalArgumentException("Duplicate case-insensitive phase id: " + phase.id());
            }
        }
    }

    public enum SceneConflict { SKIP, REPLACE }

    public record Phase(String id, String sceneId, List<String> onEnterSkills, List<Criterion> nextAny) {
        public Phase {
            id = SkillDefinition.required(id, "phase id");
            sceneId = SkillDefinition.required(sceneId, "sceneId");
            onEnterSkills = List.copyOf(Objects.requireNonNull(onEnterSkills, "onEnterSkills"));
            nextAny = List.copyOf(Objects.requireNonNull(nextAny, "nextAny"));
        }
    }

    public sealed interface Criterion permits HealthPercentAtMost, AfterTicks, Signal { }

    public record HealthPercentAtMost(double percent) implements Criterion {
        public HealthPercentAtMost {
            if (!Double.isFinite(percent) || percent < 0 || percent > 100) {
                throw new IllegalArgumentException("health-percent-at-most must be finite and between 0 and 100");
            }
        }
    }

    public record AfterTicks(long ticks) implements Criterion {
        public AfterTicks {
            if (ticks < 1) throw new IllegalArgumentException("after-ticks must be at least 1");
        }
    }

    public record Signal(String name) implements Criterion {
        public Signal {
            name = Objects.requireNonNull(name, "name").trim().toLowerCase(Locale.ROOT);
            if (name.isBlank()) throw new IllegalArgumentException("signal must not be blank");
        }
    }

    private static void finiteNonnegative(double value, String name) {
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException(name + " must be finite and nonnegative");
    }
}
