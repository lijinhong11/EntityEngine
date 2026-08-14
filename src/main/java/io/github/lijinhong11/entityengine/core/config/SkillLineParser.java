package io.github.lijinhong11.entityengine.core.config;

import io.github.lijinhong11.entityengine.core.model.ConditionCall;
import io.github.lijinhong11.entityengine.core.model.MechanicCall;
import io.github.lijinhong11.entityengine.core.model.TargeterCall;
import io.github.lijinhong11.entityengine.core.model.TriggeredSkill.TriggerType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

public final class SkillLineParser {
    public ParsedSkillLine parse(String line) {
        List<String> tokens = tokenize(line);
        if (tokens.isEmpty()) throw error("Skill line must not be blank");

        Call mechanicCall = parseCall(tokens.getFirst());
        MechanicCall mechanic = new MechanicCall(mechanicCall.name(), mechanicCall.args(), tokens.getFirst());
        TargeterCall targeter = TargeterCall.self();
        boolean hasTargeter = false;
        TriggerSpec trigger = null;
        double chance = 1.0;
        boolean hasChance = false;
        List<ConditionCall> conditions = new ArrayList<>();

        for (int i = 1; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if (token.startsWith("@")) {
                if (hasTargeter) throw error("Only one targeter is allowed");
                Call call = parseCall(token.substring(1));
                targeter = new TargeterCall(call.name(), call.args(), token.substring(1));
                hasTargeter = true;
            } else if (token.startsWith("~")) {
                if (trigger != null) throw error("Only one trigger is allowed");
                trigger = parseTrigger(token.substring(1));
            } else if (token.startsWith("?!") || token.startsWith("?")) {
                boolean negated = token.startsWith("?!");
                Call call = parseCall(token.substring(negated ? 2 : 1));
                conditions.add(new ConditionCall(call.name(), call.args(), negated, token.substring(negated ? 2 : 1)));
            } else if (token.equalsIgnoreCase("chance")) {
                if (hasChance) throw error("Only one chance is allowed");
                if (++i >= tokens.size()) throw error("Expected a number after chance");
                chance = parseChance(tokens.get(i));
                hasChance = true;
            } else {
                throw error("Unexpected token: " + token);
            }
        }
        return new ParsedSkillLine(mechanic, targeter, Optional.ofNullable(trigger), chance, conditions);
    }

    public Call parseCall(String token) {
        Objects.requireNonNull(token, "token");
        String source = token.trim();
        if (source.isEmpty()) throw error("Call must not be blank");

        int open = findUnescaped(source, '{');
        if (open < 0) {
            validateBareName(source);
            return new Call(source, Map.of());
        }
        String name = source.substring(0, open).trim();
        validateBareName(name);
        int close = matchingBrace(source, open);
        if (!source.substring(close + 1).isBlank()) {
            throw error("Unexpected text after arguments in call: " + source);
        }
        return new Call(name, parseArgs(source.substring(open + 1, close)));
    }

    private static TriggerSpec parseTrigger(String token) {
        if (token.isBlank()) throw error("Trigger name must not be blank");
        int colon = token.indexOf(':');
        String name = colon < 0 ? token : token.substring(0, colon);
        String enumName = name.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        TriggerType type;
        try {
            type = TriggerType.valueOf(enumName);
        } catch (IllegalArgumentException exception) {
            throw error("Unknown trigger: " + name);
        }
        OptionalInt interval = OptionalInt.empty();
        if (colon >= 0) {
            String value = token.substring(colon + 1).trim();
            if (value.isEmpty()) throw error("Trigger interval must not be blank");
            try {
                int ticks = Integer.parseInt(value);
                if (ticks < 0) throw error("Trigger interval must be nonnegative");
                interval = OptionalInt.of(ticks);
            } catch (NumberFormatException exception) {
                throw error("Invalid trigger interval: " + value);
            }
        }
        if (type == TriggerType.TIMER && interval.isEmpty()) {
            throw error("TIMER trigger requires an interval");
        }
        return new TriggerSpec(type, interval);
    }

    private static double parseChance(String token) {
        try {
            double value = Double.parseDouble(token);
            if (!Double.isFinite(value) || value < 0 || value > 1) {
                throw error("Chance must be between 0 and 1: " + token);
            }
            return value;
        } catch (NumberFormatException exception) {
            throw error("Invalid chance: " + token);
        }
    }

    private static Map<String, String> parseArgs(String source) {
        Map<String, String> args = new LinkedHashMap<>();
        for (String part : split(source, ';')) {
            if (part.isBlank()) continue;
            int equals = separator(part, '=');
            if (equals < 0) throw error("Expected key=value argument: " + part.trim());
            String key = unescape(part.substring(0, equals).trim());
            String value = unquote(part.substring(equals + 1).trim());
            if (key.isEmpty()) throw error("Argument key must not be blank");
            String normalized = key.toLowerCase(Locale.ROOT);
            if (args.putIfAbsent(normalized, value) != null) {
                throw error("Duplicate argument: " + key);
            }
        }
        return args;
    }

    private static List<String> tokenize(String line) {
        Objects.requireNonNull(line, "line");
        List<String> tokens = new ArrayList<>();
        StringBuilder token = new StringBuilder();
        int depth = 0;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < line.length(); i++) {
            char current = line.charAt(i);
            if (escaped) {
                token.append(current);
                escaped = false;
                continue;
            }
            if (current == '\\') {
                token.append(current);
                escaped = true;
                continue;
            }
            if (quote != 0) {
                token.append(current);
                if (current == quote) quote = 0;
                continue;
            }
            if (current == '\'' || current == '"') {
                token.append(current);
                quote = current;
            } else if (current == '{') {
                token.append(current);
                depth++;
            } else if (current == '}') {
                if (depth == 0) throw error("Unexpected closing brace at position " + i);
                token.append(current);
                depth--;
            } else if (Character.isWhitespace(current) && depth == 0) {
                if (!token.isEmpty()) {
                    tokens.add(token.toString());
                    token.setLength(0);
                }
            } else {
                token.append(current);
            }
        }
        if (escaped) throw error("Dangling escape at end of line");
        if (quote != 0) throw error("Unterminated quoted string");
        if (depth != 0) throw error("Unclosed argument brace");
        if (!token.isEmpty()) tokens.add(token.toString());
        return tokens;
    }

    private static List<String> split(String source, char delimiter) {
        List<String> parts = new ArrayList<>();
        StringBuilder part = new StringBuilder();
        int depth = 0;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);
            if (escaped) {
                part.append(current);
                escaped = false;
            } else if (current == '\\') {
                part.append(current);
                escaped = true;
            } else if (quote != 0) {
                part.append(current);
                if (current == quote) quote = 0;
            } else if (current == '\'' || current == '"') {
                part.append(current);
                quote = current;
            } else if (current == '{') {
                part.append(current);
                depth++;
            } else if (current == '}') {
                if (depth == 0) throw error("Unexpected closing brace in arguments");
                part.append(current);
                depth--;
            } else if (current == delimiter && depth == 0) {
                parts.add(part.toString());
                part.setLength(0);
            } else {
                part.append(current);
            }
        }
        if (escaped) throw error("Dangling escape in arguments");
        if (quote != 0) throw error("Unterminated quote in arguments");
        if (depth != 0) throw error("Unclosed nested argument brace");
        parts.add(part.toString());
        return parts;
    }

    private static int separator(String source, char delimiter) {
        int depth = 0;
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);
            if (escaped) escaped = false;
            else if (current == '\\') escaped = true;
            else if (quote != 0 && current == quote) quote = 0;
            else if (quote == 0 && (current == '\'' || current == '"')) quote = current;
            else if (quote == 0 && current == '{') depth++;
            else if (quote == 0 && current == '}') {
                if (depth == 0) throw error("Unexpected closing brace in arguments");
                depth--;
            } else if (quote == 0 && depth == 0 && current == delimiter) return i;
        }
        return -1;
    }

    private static int findUnescaped(String source, char wanted) {
        char quote = 0;
        boolean escaped = false;
        for (int i = 0; i < source.length(); i++) {
            char current = source.charAt(i);
            if (escaped) escaped = false;
            else if (current == '\\') escaped = true;
            else if (quote != 0 && current == quote) quote = 0;
            else if (quote == 0 && (current == '\'' || current == '"')) quote = current;
            else if (quote == 0 && current == wanted) return i;
        }
        return -1;
    }

    private static int matchingBrace(String source, int open) {
        char quote = 0;
        boolean escaped = false;
        int depth = 0;
        for (int i = open; i < source.length(); i++) {
            char current = source.charAt(i);
            if (escaped) escaped = false;
            else if (current == '\\') escaped = true;
            else if (quote != 0 && current == quote) quote = 0;
            else if (quote == 0 && (current == '\'' || current == '"')) quote = current;
            else if (quote == 0 && current == '{') depth++;
            else if (quote == 0 && current == '}' && --depth == 0) return i;
        }
        throw error("Unclosed argument brace in call: " + source);
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            if ((first == '\'' || first == '"') && value.charAt(value.length() - 1) == first) {
                return unescape(value.substring(1, value.length() - 1));
            }
        }
        if (!value.isEmpty() && (value.charAt(0) == '\'' || value.charAt(0) == '"')) {
            throw error("Mismatched argument quotes: " + value);
        }
        return unescape(value);
    }

    private static String unescape(String value) {
        StringBuilder result = new StringBuilder(value.length());
        boolean escaped = false;
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if (escaped) {
                result.append(current);
                escaped = false;
            } else if (current == '\\') {
                escaped = true;
            } else {
                result.append(current);
            }
        }
        if (escaped) throw error("Dangling escape in value: " + value);
        return result.toString();
    }

    private static void validateBareName(String name) {
        if (name.isBlank()) throw error("Call name must not be blank");
        if (name.chars().anyMatch(Character::isWhitespace)) throw error("Call name contains whitespace: " + name);
        if (name.indexOf('}') >= 0) throw error("Unexpected closing brace in call: " + name);
    }

    private static IllegalArgumentException error(String message) {
        return new IllegalArgumentException(message);
    }

    public record ParsedSkillLine(
            MechanicCall mechanic, TargeterCall targeter, Optional<TriggerSpec> trigger,
            double chance, List<ConditionCall> conditions
    ) {
        public ParsedSkillLine {
            Objects.requireNonNull(mechanic, "mechanic");
            Objects.requireNonNull(targeter, "targeter");
            Objects.requireNonNull(trigger, "trigger");
            conditions = List.copyOf(Objects.requireNonNull(conditions, "conditions"));
            if (!Double.isFinite(chance) || chance < 0 || chance > 1) throw error("Chance must be between 0 and 1");
        }
    }

    public record TriggerSpec(TriggerType type, OptionalInt intervalTicks) {
        public TriggerSpec {
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(intervalTicks, "intervalTicks");
            if (intervalTicks.isPresent() && intervalTicks.getAsInt() < 0) throw error("Interval must be nonnegative");
        }
    }

    public record Call(String name, Map<String, String> args) {
        public Call {
            name = Objects.requireNonNull(name, "name").trim().toLowerCase(Locale.ROOT);
            if (name.isEmpty()) throw error("Call name must not be blank");
            args = Map.copyOf(Objects.requireNonNull(args, "args"));
        }
    }
}
