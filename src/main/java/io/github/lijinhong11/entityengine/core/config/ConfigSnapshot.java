package io.github.lijinhong11.entityengine.core.config;

import io.github.lijinhong11.entityengine.core.model.DropTableDefinition;
import io.github.lijinhong11.entityengine.core.model.EncounterDefinition;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import io.github.lijinhong11.entityengine.core.model.MobDefinition;
import io.github.lijinhong11.entityengine.core.model.SkillDefinition;
import io.github.lijinhong11.entityengine.core.model.SpawnerDefinition;
import io.github.lijinhong11.entityengine.core.model.TriggerZoneDefinition;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public record ConfigSnapshot(
        Map<String, MobDefinition> mobs,
        Map<String, SkillDefinition> skills,
        Map<String, DropTableDefinition> drops,
        Map<String, SpawnerDefinition> spawners,
        Map<String, SceneDefinition> scenes,
        Map<String, EncounterDefinition> encounters,
        Map<String, TriggerZoneDefinition> triggerZones
) {
    public ConfigSnapshot {
        mobs = normalized(mobs, "mobs");
        skills = normalized(skills, "skills");
        drops = normalized(drops, "drops");
        spawners = normalized(spawners, "spawners");
        scenes = normalized(scenes, "scenes");
        encounters = normalized(encounters, "encounters");
        triggerZones = normalized(triggerZones, "triggerZones");
    }

    public static ConfigSnapshot empty() {
        return new ConfigSnapshot(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
    }

    public Optional<MobDefinition> mob(String id) {
        return Optional.ofNullable(mobs.get(key(id)));
    }

    public Optional<SkillDefinition> skill(String id) {
        return Optional.ofNullable(skills.get(key(id)));
    }

    public Optional<DropTableDefinition> dropTable(String id) {
        return Optional.ofNullable(drops.get(key(id)));
    }

    public Optional<SpawnerDefinition> spawner(String id) {
        return Optional.ofNullable(spawners.get(key(id)));
    }

    public Optional<SceneDefinition> scene(String id) {
        return Optional.ofNullable(scenes.get(key(id)));
    }

    public Optional<EncounterDefinition> encounter(String id) {
        return Optional.ofNullable(encounters.get(key(id)));
    }

    public Optional<TriggerZoneDefinition> triggerZone(String id) {
        return Optional.ofNullable(triggerZones.get(key(id)));
    }

    public Set<String> mobIds() { return mobs.keySet(); }
    public Set<String> skillIds() { return skills.keySet(); }
    public Set<String> dropTableIds() { return drops.keySet(); }
    public Set<String> spawnerIds() { return spawners.keySet(); }
    public Set<String> sceneIds() { return scenes.keySet(); }
    public Set<String> encounterIds() { return encounters.keySet(); }
    public Set<String> triggerZoneIds() { return triggerZones.keySet(); }

    private static String key(String id) {
        return Objects.requireNonNull(id, "id").toLowerCase(Locale.ROOT);
    }

    private static <T> Map<String, T> normalized(Map<String, T> source, String name) {
        Objects.requireNonNull(source, name);
        Map<String, T> result = new LinkedHashMap<>();
        source.forEach((id, value) -> {
            String normalized = key(id);
            if (normalized.isBlank()) {
                throw new IllegalArgumentException(name + " contains a blank id");
            }
            if (result.putIfAbsent(normalized, Objects.requireNonNull(value, name + "[" + id + "]")) != null) {
                throw new IllegalArgumentException(name + " contains duplicate case-insensitive id: " + id);
            }
        });
        return Map.copyOf(result);
    }
}
