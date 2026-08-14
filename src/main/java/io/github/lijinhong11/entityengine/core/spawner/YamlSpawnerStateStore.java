package io.github.lijinhong11.entityengine.core.spawner;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** UTF-8 YAML state store at {@code data/spawners.yml}. */
public final class YamlSpawnerStateStore implements SpawnerStateStore {
    private final Path file;

    public YamlSpawnerStateStore(JavaPlugin plugin) {
        this(Objects.requireNonNull(plugin, "plugin").getDataFolder().toPath().resolve("data").resolve("spawners.yml"));
    }

    public YamlSpawnerStateStore(Path file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    @Override
    public Map<String, StoredState> load() throws IOException {
        if (!Files.isRegularFile(file)) return Map.of();
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (InvalidConfigurationException exception) {
            throw new IOException("Invalid spawner state YAML: " + file, exception);
        }
        Map<String, StoredState> result = new LinkedHashMap<>();
        for (Map<?, ?> entry : yaml.getMapList("spawners")) {
            Object rawId = entry.get("id");
            if (!(rawId instanceof String id) || id.isBlank()) continue;
            result.put(id, new StoredState(bool(entry.get("enabled"), true),
                    number(entry.get("next-attempt-ms")), number(entry.get("warmup-until-ms"))));
        }
        return Map.copyOf(result);
    }

    @Override
    public void save(Map<String, StoredState> states) throws IOException {
        Objects.requireNonNull(states, "states");
        YamlConfiguration yaml = new YamlConfiguration();
        List<Map<String, Object>> entries = states.entrySet().stream().map(entry -> Map.<String, Object>of(
                "id", entry.getKey(),
                "enabled", entry.getValue().enabled(),
                "next-attempt-ms", entry.getValue().nextAttemptEpochMillis(),
                "warmup-until-ms", entry.getValue().warmupUntilEpochMillis())).toList();
        yaml.set("spawners", entries);
        Path parent = file.getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.writeString(file, yaml.saveToString(), StandardCharsets.UTF_8);
    }

    private static boolean bool(Object value, boolean fallback) {
        return value instanceof Boolean result ? result : fallback;
    }

    private static long number(Object value) {
        return value instanceof Number number ? Math.max(0, number.longValue()) : 0;
    }
}
