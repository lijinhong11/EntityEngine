package io.github.lijinhong11.entityengine.core.config.load;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

final class ValueReader {
    private final ConfigurationSection section;
    private final String path;
    private final Map<String, String> keys = new LinkedHashMap<>();

    ValueReader(ConfigurationSection section, String path) {
        this.section = Objects.requireNonNull(section, "section");
        this.path = Objects.requireNonNull(path, "path");
        for (String key : section.getKeys(false)) {
            String normalized = normalize(key);
            String previous = keys.putIfAbsent(normalized, key);
            if (previous != null) {
                throw fail(path(normalized), "Duplicate property differing only by case: " + previous + ", " + key);
            }
        }
    }

    ConfigurationSection raw() {
        return section;
    }

    static ValueReader mapping(Map<?, ?> values, String path) {
        YamlConfiguration configuration = new YamlConfiguration();
        put(configuration, values);
        return new ValueReader(configuration, path);
    }

    String path(String key) {
        return path.isEmpty() ? key : path + "." + key;
    }

    boolean has(String key) {
        return keys.containsKey(normalize(key));
    }

    Object raw(String key) {
        return section.get(actual(key));
    }

    String requiredString(String key) {
        if (!has(key)) throw fail(path(key), "Required value is missing");
        return string(key, null);
    }

    String string(String key, String fallback) {
        if (!has(key)) return fallback;
        Object value = raw(key);
        if (!(value instanceof String text)) throw type(key, "a string");
        if (text.isBlank()) throw fail(path(key), "Value must not be blank");
        return text.trim();
    }

    boolean bool(String key, boolean fallback) {
        if (!has(key)) return fallback;
        Object value = raw(key);
        if (!(value instanceof Boolean result)) throw type(key, "a boolean");
        return result;
    }

    int integer(String key, int fallback, int minimum) {
        if (!has(key)) return fallback;
        Object value = raw(key);
        if (!(value instanceof Number number) || number.doubleValue() != number.intValue()) {
            throw type(key, "an integer");
        }
        int result = number.intValue();
        if (result < minimum) throw fail(path(key), "Value must be at least " + minimum);
        return result;
    }

    double number(String key, double fallback, double minimum) {
        if (!has(key)) return fallback;
        Object value = raw(key);
        if (!(value instanceof Number number)) throw type(key, "a number");
        double result = number.doubleValue();
        if (!Double.isFinite(result) || result < minimum) {
            throw fail(path(key), "Value must be finite and at least " + minimum);
        }
        return result;
    }

    float floating(String key, float fallback) {
        if (!has(key)) return fallback;
        Object value = raw(key);
        if (!(value instanceof Number number) || !Float.isFinite(number.floatValue())) {
            throw type(key, "a finite number");
        }
        return number.floatValue();
    }

    <E extends Enum<E>> E enumValue(String key, Class<E> type, E fallback) {
        if (!has(key)) return fallback;
        String value = string(key, null);
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException exception) {
            throw fail(path(key), "Unknown " + type.getSimpleName() + ": " + value);
        }
    }

    ValueReader requiredSection(String key) {
        if (!has(key)) throw fail(path(key), "Required mapping is missing");
        return section(key);
    }

    ValueReader section(String key) {
        ConfigurationSection child = section.getConfigurationSection(actual(key));
        if (child == null) throw type(key, "a mapping");
        return new ValueReader(child, path(key));
    }

    List<String> strings(String key) {
        if (!has(key)) return List.of();
        Object raw = raw(key);
        if (!(raw instanceof List<?> list)) throw type(key, "a list of strings");
        List<String> result = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            Object item = list.get(i);
            if (!(item instanceof String text) || text.isBlank()) {
                throw fail(path(key) + "[" + i + "]", "Expected a nonblank string");
            }
            result.add(text.trim());
        }
        return result;
    }

    List<Map<?, ?>> mappings(String key) {
        if (!has(key)) return List.of();
        Object raw = raw(key);
        if (!(raw instanceof List<?> list)) throw type(key, "a list of mappings");
        List<Map<?, ?>> result = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            if (!(list.get(i) instanceof Map<?, ?> map)) {
                throw fail(path(key) + "[" + i + "]", "Expected a mapping");
            }
            result.add(map);
        }
        return result;
    }

    void onlyKeys(String... allowed) {
        List<String> expected = List.of(allowed).stream().map(ValueReader::normalize).toList();
        for (String key : keys.keySet()) {
            if (!expected.contains(key)) throw fail(path(key), "Unknown property");
        }
    }

    private String actual(String key) {
        return keys.getOrDefault(normalize(key), key);
    }

    private static String normalize(String key) {
        return key.toLowerCase(Locale.ROOT);
    }

    private static void put(ConfigurationSection target, Map<?, ?> values) {
        for (Map.Entry<?, ?> entry : values.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw fail(target.getCurrentPath(), "Mapping keys must be strings");
            }
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nested) {
                put(target.createSection(key), nested);
            } else {
                target.set(key, value);
            }
        }
    }

    static Failure fail(String path, String message) {
        return new Failure(path, message);
    }

    private Failure type(String key, String expected) {
        return fail(path(key), "Expected " + expected);
    }

    static final class Failure extends IllegalArgumentException {
        private final String configPath;

        Failure(String configPath, String message) {
            super(message);
            this.configPath = configPath;
        }

        String configPath() {
            return configPath;
        }
    }
}
