package io.github.lijinhong11.entityengine.core.config.load;

import io.github.lijinhong11.entityengine.core.config.SkillLineParser;
import io.github.lijinhong11.entityengine.core.model.DropTableDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class DropConfigParser {
    private final SkillLineParser lines;

    DropConfigParser(SkillLineParser lines) {
        this.lines = lines;
    }

    DropTableDefinition parse(String id, ValueReader reader) {
        reader.onlyKeys("min-items", "max-items", "drops");
        int minItems = reader.integer("min-items", 0, 0);
        int maxItems = reader.integer("max-items", Integer.MAX_VALUE, 0);
        if (maxItems < minItems) throw ValueReader.fail(reader.path("max-items"), "max-items must be at least min-items");
        List<DropTableDefinition.DropEntry> entries = new ArrayList<>();
        List<String> source = reader.strings("drops");
        for (int i = 0; i < source.size(); i++) {
            String path = reader.path("drops") + "[" + i + "]";
            try {
                entries.add(parseEntry(source.get(i)));
            } catch (IllegalArgumentException exception) {
                throw ValueReader.fail(path, exception.getMessage());
            }
        }
        return new DropTableDefinition(id, minItems, maxItems, entries);
    }

    private DropTableDefinition.DropEntry parseEntry(String source) {
        List<String> tokens = tokens(source);
        if (tokens.isEmpty()) throw new IllegalArgumentException("Drop entry must not be blank");
        String first = tokens.getFirst();
        String lower = first.toLowerCase(Locale.ROOT);
        if (lower.startsWith("command{")) {
            if (tokens.size() != 2) throw new IllegalArgumentException("Expected command{c=\"...\"} chance");
            SkillLineParser.Call call = lines.parseCall(first);
            if (!call.name().equals("command") || call.args().size() != 1 || !call.args().containsKey("c")) {
                throw new IllegalArgumentException("Command drop requires command{c=\"...\"}");
            }
            return new DropTableDefinition.CommandDrop(call.args().get("c"), chance(tokens, 1));
        }
        if (lower.startsWith("table{")) {
            if (tokens.size() != 2) throw new IllegalArgumentException("Expected table{name=ID} chance");
            SkillLineParser.Call call = lines.parseCall(first);
            if (!call.name().equals("table") || call.args().size() != 1 || !call.args().containsKey("name")) {
                throw new IllegalArgumentException("Nested table drop requires table{name=ID}");
            }
            return new DropTableDefinition.TableDrop(call.args().get("name"), chance(tokens, 1));
        }
        if (lower.equals("exp")) {
            if (tokens.size() != 3) throw new IllegalArgumentException("Expected exp min[-max] chance");
            int[] range = range(tokens.get(1));
            return new DropTableDefinition.ExperienceDrop(range[0], range[1], chance(tokens, 2));
        }
        if (tokens.size() > 3) throw new IllegalArgumentException("Expected ITEM [min[-max]] [chance]");
        int[] range = tokens.size() >= 2 ? range(tokens.get(1)) : new int[]{1, 1};
        return new DropTableDefinition.ItemDrop(first, range[0], range[1], chance(tokens, 2));
    }

    private static int[] range(String token) {
        int dash = token.indexOf('-');
        try {
            int min = Integer.parseInt(dash < 0 ? token : token.substring(0, dash));
            int max = Integer.parseInt(dash < 0 ? token : token.substring(dash + 1));
            if (min < 0 || max < min) throw new IllegalArgumentException("Invalid range: " + token);
            return new int[]{min, max};
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid range: " + token);
        }
    }

    private static double chance(List<String> tokens, int index) {
        if (tokens.size() <= index) return 1;
        try {
            double chance = Double.parseDouble(tokens.get(index));
            if (!Double.isFinite(chance) || chance < 0 || chance > 1) throw new IllegalArgumentException("Chance must be between 0 and 1");
            return chance;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid chance: " + tokens.get(index));
        }
    }

    private static List<String> tokens(String source) {
        List<String> result = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        int braces = 0;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char c = source.charAt(i);
            if (escaped) { token.append(c); escaped = false; }
            else if (c == '\\') { token.append(c); escaped = true; }
            else if (quote != 0) { token.append(c); if (c == quote) quote = 0; }
            else if (c == '\'' || c == '"') { token.append(c); quote = c; }
            else if (c == '{') { token.append(c); braces++; }
            else if (c == '}') { if (braces-- == 0) throw new IllegalArgumentException("Unexpected closing brace"); token.append(c); }
            else if (Character.isWhitespace(c) && braces == 0) { if (!token.isEmpty()) { result.add(token.toString()); token.setLength(0); } }
            else token.append(c);
        }
        if (escaped || quote != 0 || braces != 0) throw new IllegalArgumentException("Unclosed quote, escape, or brace");
        if (!token.isEmpty()) result.add(token.toString());
        return result;
    }
}
