package io.github.lijinhong11.entityengine.core.model;

import java.util.List;
import java.util.Objects;

public record DropTableDefinition(String id, int minItems, int maxItems, List<DropEntry> entries) {
    public DropTableDefinition {
        id = SkillDefinition.required(id, "id");
        if (minItems < 0 || maxItems < minItems) throw new IllegalArgumentException("Invalid drop table item range");
        entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    }

    public sealed interface DropEntry permits ItemDrop, ExperienceDrop, CommandDrop, TableDrop { }

    public record ItemDrop(String item, int min, int max, double chance) implements DropEntry {
        public ItemDrop {
            item = SkillDefinition.required(item, "item");
            range(min, max, "item amount");
            validateChance(chance);
        }
    }

    public record ExperienceDrop(int min, int max, double chance) implements DropEntry {
        public ExperienceDrop {
            range(min, max, "experience");
            validateChance(chance);
        }
    }

    public record CommandDrop(String command, double chance) implements DropEntry {
        public CommandDrop {
            command = SkillDefinition.required(command, "command");
            validateChance(chance);
        }
    }

    public record TableDrop(String table, double chance) implements DropEntry {
        public TableDrop {
            table = SkillDefinition.required(table, "table");
            validateChance(chance);
        }
    }

    private static void range(int min, int max, String name) {
        if (min < 0 || max < min) throw new IllegalArgumentException("Invalid " + name + " range");
    }

    private static void validateChance(double value) {
        if (!Double.isFinite(value) || value < 0 || value > 1) throw new IllegalArgumentException("Chance must be between 0 and 1");
    }
}
