package io.github.lijinhong11.entityengine.core.config.load;

import io.github.lijinhong11.entityengine.core.config.ConfigDiagnostic;
import io.github.lijinhong11.entityengine.core.config.ConfigLoadResult;
import io.github.lijinhong11.entityengine.core.config.ConfigSnapshot;
import io.github.lijinhong11.entityengine.core.config.SkillLineParser;
import io.github.lijinhong11.entityengine.core.model.DropTableDefinition;
import io.github.lijinhong11.entityengine.core.model.EncounterDefinition;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import io.github.lijinhong11.entityengine.core.model.MobDefinition;
import io.github.lijinhong11.entityengine.core.model.SkillDefinition;
import io.github.lijinhong11.entityengine.core.model.SkillEntry;
import io.github.lijinhong11.entityengine.core.model.SpawnerDefinition;
import io.github.lijinhong11.entityengine.core.model.TriggerZoneDefinition;
import io.github.lijinhong11.entityengine.core.skill.ExternalSkillProvider;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import io.github.lijinhong11.entityengine.core.skill.SkillReference;
import io.github.lijinhong11.entityengine.core.skill.SkillResolver;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;

public final class ConfigLoader {
    private final JavaPlugin plugin;
    private final Path dataFolder;
    private final SkillLineParser skillLines = new SkillLineParser();
    private final SkillResolver resolver;
    private final ExternalContentProvider external;

    public ConfigLoader(JavaPlugin plugin, Path dataFolder) {
        this(plugin, dataFolder, ExternalSkillProvider.NONE);
    }

    public ConfigLoader(JavaPlugin plugin, Path dataFolder, ExternalSkillProvider external) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.dataFolder = Objects.requireNonNull(dataFolder, "dataFolder").toAbsolutePath().normalize();
        this.resolver = new SkillResolver(Objects.requireNonNull(external, "external"));
        this.external = external instanceof ExternalContentProvider content ? content : ExternalContentProvider.NONE;
    }

    public ConfigLoader(JavaPlugin plugin) {
        this(plugin, plugin.getDataFolder().toPath());
    }

    public ConfigLoadResult load() {
        List<ConfigDiagnostic> diagnostics = new ArrayList<>();
        Loaded<MobDefinition> mobs = loadDirectory("Mobs", new MobConfigParser(skillLines)::parse, diagnostics);
        Loaded<SkillDefinition> skills = loadDirectory("Skills", new SkillConfigParser(skillLines)::parse, diagnostics);
        Loaded<DropTableDefinition> drops = loadDirectory("DropTables", new DropConfigParser(skillLines)::parse, diagnostics);
        Loaded<SpawnerDefinition> spawners = loadDirectory("Spawners", new SpawnerConfigParser(skillLines)::parse, diagnostics);
        Loaded<SceneDefinition> scenes = loadDirectory("Scenes", new SceneConfigParser(skillLines)::parse, diagnostics);
        Loaded<EncounterDefinition> encounters = loadDirectory("Encounters", new EncounterConfigParser()::parse, diagnostics);
        Loaded<TriggerZoneDefinition> triggerZones = loadDirectory("TriggerZones", new TriggerZoneConfigParser()::parse, diagnostics);

        ConfigSnapshot snapshot = new ConfigSnapshot(mobs.values(), skills.values(), drops.values(), spawners.values(),
                scenes.values(), encounters.values(), triggerZones.values());
        validate(snapshot, mobs.sources(), skills.sources(), drops.sources(), spawners.sources(), scenes.sources(),
                encounters.sources(), triggerZones.sources(), diagnostics);
        return new ConfigLoadResult(snapshot, diagnostics);
    }

    private <T> Loaded<T> loadDirectory(String name, BiFunction<String, ValueReader, T> parser,
                                        List<ConfigDiagnostic> diagnostics) {
        Path directory = dataFolder.resolve(name);
        Map<String, T> values = new LinkedHashMap<>();
        Map<String, Source> sources = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        if (!Files.isDirectory(directory)) return new Loaded<>(values, sources);

        List<Path> files;
        try (var paths = Files.walk(directory)) {
            files = paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".yml"))
                    .sorted(Comparator.comparing(path -> directory.relativize(path).toString()))
                    .toList();
        } catch (IOException exception) {
            error(diagnostics, directory, "", "Cannot scan directory: " + exception.getMessage());
            return new Loaded<>(values, sources);
        }

        for (Path file : files) {
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.load(file.toFile());
            } catch (IOException | InvalidConfigurationException exception) {
                error(diagnostics, file, "", "Cannot load YAML: " + exception.getMessage());
                continue;
            }
            for (String id : yaml.getKeys(false)) {
                String normalized = key(id);
                if (normalized.isBlank()) {
                    error(diagnostics, file, id, "Definition ID must not be blank");
                    continue;
                }
                if (normalized.startsWith("ee:") || normalized.startsWith("mm:")) {
                    error(diagnostics, file, id, "Local definition IDs must not use reserved namespace prefixes");
                    continue;
                }
                if (!seen.add(normalized)) {
                    error(diagnostics, file, id, "Duplicate case-insensitive definition ID: " + id);
                    continue;
                }
                ConfigurationSection section = yaml.getConfigurationSection(id);
                if (section == null) {
                    error(diagnostics, file, id, "Definition must be a mapping");
                    continue;
                }
                try {
                    T value = parser.apply(id, new ValueReader(section, id));
                    values.put(id, value);
                    sources.put(normalized, new Source(file, id));
                } catch (ValueReader.Failure failure) {
                    error(diagnostics, file, failure.configPath(), failure.getMessage());
                } catch (RuntimeException exception) {
                    error(diagnostics, file, id, message(exception));
                }
            }
        }
        return new Loaded<>(values, sources);
    }

    private void validate(ConfigSnapshot snapshot, Map<String, Source> mobSources, Map<String, Source> skillSources,
                          Map<String, Source> dropSources, Map<String, Source> spawnerSources,
                           Map<String, Source> sceneSources, Map<String, Source> encounterSources,
                           Map<String, Source> triggerZoneSources,
                           List<ConfigDiagnostic> diagnostics) {
        for (MobDefinition mob : snapshot.mobs().values()) {
            Source source = mobSources.get(key(mob.id()));
            for (int i = 0; i < mob.drops().size(); i++) {
                if (!dropExists(mob.drops().get(i), snapshot)) {
                    referenceError(diagnostics, source, "drops[" + i + "]", "Unknown drop table: " + mob.drops().get(i));
                }
            }
            for (int i = 0; i < mob.skills().size(); i++) {
                String skill = mob.skills().get(i).skillId();
                if (!resolver.exists(skill, snapshot)) referenceError(diagnostics, source, "skills[" + i + "]", "Unknown skill: " + skill);
            }
        }

        for (SkillDefinition skill : snapshot.skills().values()) {
            Source source = skillSources.get(key(skill.id()));
            for (int i = 0; i < skill.entries().size(); i++) {
                SkillEntry entry = skill.entries().get(i);
                if (localComponent(entry.mechanic().name(), "skill")) {
                    String target = entry.mechanic().args().get("s");
                    if (target == null || target.isBlank()) {
                        referenceError(diagnostics, source, "skills[" + i + "]", "skill mechanic requires s=ID");
                    } else if (!resolver.exists(target, snapshot)) {
                        referenceError(diagnostics, source, "skills[" + i + "]", "Unknown skill: " + target);
                    }
                } else if (localComponent(entry.mechanic().name(), "summon")) {
                    String target = entry.mechanic().args().get("type");
                    if (target == null || target.isBlank() || !mobExists(target, snapshot))
                        referenceError(diagnostics, source, "skills[" + i + "]", "Unknown summon mob: " + target);
                } else if (localComponent(entry.mechanic().name(), "drop")) {
                    String target = entry.mechanic().args().getOrDefault("table", entry.mechanic().args().get("name"));
                    if (target == null || target.isBlank() || !dropExists(target, snapshot))
                        referenceError(diagnostics, source, "skills[" + i + "]", "Unknown drop table: " + target);
                } else if (localComponent(entry.mechanic().name(), "encounter")) {
                    validateEncounterMechanic(snapshot, source, "skills[" + i + "]", entry.mechanic().args(), diagnostics);
                }
            }
        }

        for (DropTableDefinition drop : snapshot.drops().values()) {
            Source source = dropSources.get(key(drop.id()));
            for (int i = 0; i < drop.entries().size(); i++) {
                if (drop.entries().get(i) instanceof DropTableDefinition.TableDrop nested
                         && !dropExists(nested.table(), snapshot)) {
                    referenceError(diagnostics, source, "drops[" + i + "]", "Unknown drop table: " + nested.table());
                }
            }
        }

        for (SpawnerDefinition spawner : snapshot.spawners().values()) {
            Source source = spawnerSources.get(key(spawner.id()));
            if (!mobExists(spawner.mobId(), snapshot)) referenceError(diagnostics, source, "mob", "Unknown mob: " + spawner.mobId());
            if (spawner.encounterId() != null) {
                SkillReference mobReference = parseReference(spawner.mobId());
                if (mobReference == null || mobReference.namespace() == SkillReference.Namespace.MYTHIC
                        || snapshot.mob(mobReference.id()).isEmpty()) {
                    referenceError(diagnostics, source, "encounter", "Encounter spawners require a local EntityEngine mob");
                }
                EncounterDefinition encounter = snapshot.encounter(spawner.encounterId()).orElse(null);
                if (encounter == null) referenceError(diagnostics, source, "encounter", "Unknown encounter: " + spawner.encounterId());
                else if (mobReference != null) {
                    SkillReference encounterMob = parseReference(encounter.mobId());
                    if (encounterMob == null || !encounterMob.id().equalsIgnoreCase(mobReference.id()))
                        referenceError(diagnostics, source, "encounter", "Encounter mob does not match spawner mob: " + encounter.mobId());
                }
            }
            for (int i = 0; i < spawner.onSpawnSkills().size(); i++) {
                String skill = spawner.onSpawnSkills().get(i);
                if (!resolver.exists(skill, snapshot)) referenceError(diagnostics, source, "on-spawn-skills[" + i + "]", "Unknown skill: " + skill);
            }
        }

        for (SceneDefinition scene : snapshot.scenes().values()) {
            Source source = sceneSources.get(key(scene.id()));
            for (SceneDefinition.SceneEntityDefinition entity : scene.entities().values()) {
                for (Map.Entry<SceneDefinition.ClickType, List<SceneDefinition.SceneActionCall>> click : entity.actions().entrySet()) {
                    validateActions(snapshot, source, "entities." + entity.id() + ".actions."
                            + (click.getKey() == SceneDefinition.ClickType.RIGHT ? "right-click" : "left-click"), click.getValue(), diagnostics);
                }
                for (int i = 0; i < entity.behaviors().size(); i++) {
                    validateActions(snapshot, source, "entities." + entity.id() + ".behaviors[" + i + "].actions",
                            entity.behaviors().get(i).actions(), diagnostics);
                }
            }
        }
        for (EncounterDefinition encounter : snapshot.encounters().values()) {
            Source source = encounterSources.get(key(encounter.id()));
            SkillReference mobReference = parseReference(encounter.mobId());
            if (mobReference == null || mobReference.namespace() == SkillReference.Namespace.MYTHIC
                    || snapshot.mob(mobReference.id()).isEmpty()) {
                referenceError(diagnostics, source, "mob", "Encounter mob must resolve to a local EntityEngine mob: " + encounter.mobId());
            }
            for (EncounterDefinition.Phase phase : encounter.phases()) {
                String base = "phases." + phase.id();
                if (snapshot.scene(phase.sceneId()).isEmpty())
                    referenceError(diagnostics, source, base + ".scene", "Unknown local scene: " + phase.sceneId());
                for (int i = 0; i < phase.onEnterSkills().size(); i++) {
                    String skill = phase.onEnterSkills().get(i);
                    if (!resolver.exists(skill, snapshot))
                        referenceError(diagnostics, source, base + ".on-enter-skills[" + i + "]", "Unknown skill: " + skill);
                }
            }
        }
        for (TriggerZoneDefinition zone : snapshot.triggerZones().values()) {
            Source source = triggerZoneSources.get(key(zone.id()));
            validateSpawnerActions(snapshot, source, "on-enter", zone.spec().actions().onEnter(), diagnostics);
            validateSpawnerActions(snapshot, source, "on-exit", zone.spec().actions().onExit(), diagnostics);
        }
        detectSkillCycles(snapshot, skillSources, diagnostics);
        detectDropCycles(snapshot, dropSources, diagnostics);
    }

    private boolean mobExists(String raw, ConfigSnapshot snapshot) {
        SkillReference reference;
        try { reference = SkillReference.parse(raw); } catch (IllegalArgumentException exception) { return false; }
        return switch (reference.namespace()) {
            case LOCAL -> snapshot.mob(reference.id()).isPresent();
            case MYTHIC -> external.mobIds().contains(reference.id());
            case UNQUALIFIED -> snapshot.mob(reference.id()).isPresent() || external.mobIds().contains(reference.id());
        };
    }

    private static SkillReference parseReference(String raw) {
        try { return SkillReference.parse(raw); }
        catch (IllegalArgumentException exception) { return null; }
    }

    private boolean dropExists(String raw, ConfigSnapshot snapshot) {
        SkillReference reference;
        try { reference = SkillReference.parse(raw); } catch (IllegalArgumentException exception) { return false; }
        return switch (reference.namespace()) {
            case LOCAL -> snapshot.dropTable(reference.id()).isPresent();
            case MYTHIC -> external.dropIds().contains(reference.id());
            case UNQUALIFIED -> snapshot.dropTable(reference.id()).isPresent() || external.dropIds().contains(reference.id());
        };
    }

    private boolean spawnerExists(String raw, ConfigSnapshot snapshot) {
        SkillReference reference;
        try { reference = SkillReference.parse(raw); } catch (IllegalArgumentException exception) { return false; }
        return switch (reference.namespace()) {
            case LOCAL -> snapshot.spawner(reference.id()).isPresent();
            case MYTHIC -> external.spawnerExists(reference.id());
            case UNQUALIFIED -> snapshot.spawner(reference.id()).isPresent() || external.spawnerExists(reference.id());
        };
    }

    private void validateSpawnerActions(ConfigSnapshot snapshot, Source source, String path,
                                        List<io.github.lijinhong11.entityengine.core.api.TriggerZoneApi.SpawnerAction> actions,
                                        List<ConfigDiagnostic> diagnostics) {
        for (int i = 0; i < actions.size(); i++) {
            String target = actions.get(i).spawner();
            if (!spawnerExists(target, snapshot)) {
                referenceError(diagnostics, source, path + "[" + i + "].spawner", "Unknown spawner: " + target);
            }
        }
    }

    private void validateActions(ConfigSnapshot snapshot, Source source, String path,
                                 List<SceneDefinition.SceneActionCall> actions, List<ConfigDiagnostic> diagnostics) {
        for (int i = 0; i < actions.size(); i++) {
            SceneDefinition.SceneActionCall action = actions.get(i);
            if (!localComponent(action.name(), "skill")) continue;
            String target = action.args().get("s");
            if (target == null || target.isBlank()) referenceError(diagnostics, source, path + "[" + i + "]", "skill action requires s=ID");
            else if (!resolver.exists(target, snapshot)) referenceError(diagnostics, source, path + "[" + i + "]", "Unknown skill: " + target);
        }
    }

    private static void validateEncounterMechanic(ConfigSnapshot snapshot, Source source, String path,
                                                   Map<String, String> args, List<ConfigDiagnostic> diagnostics) {
        String action = args.getOrDefault("action", "start").trim().toLowerCase(Locale.ROOT);
        switch (action) {
            case "start" -> {
                String id = args.get("id");
                SkillReference reference = parseReference(id);
                if (reference == null || reference.namespace() == SkillReference.Namespace.MYTHIC
                        || snapshot.encounter(reference.id()).isEmpty()) {
                    referenceError(diagnostics, source, path, "encounter start requires a valid local encounter id");
                }
            }
            case "stop" -> { }
            case "signal" -> {
                String signal = args.get("signal");
                if (signal == null || signal.isBlank())
                    referenceError(diagnostics, source, path, "encounter signal requires a nonblank signal");
            }
            default -> referenceError(diagnostics, source, path,
                    "Unknown encounter action: " + action + " (expected start, stop, or signal)");
        }
    }

    private static void detectSkillCycles(ConfigSnapshot snapshot, Map<String, Source> sources,
                                          List<ConfigDiagnostic> diagnostics) {
        Map<String, Integer> state = new HashMap<>();
        for (String id : snapshot.skillIds()) skillDfs(id, snapshot, sources, state, diagnostics);
    }

    private static void skillDfs(String id, ConfigSnapshot snapshot, Map<String, Source> sources,
                                 Map<String, Integer> state, List<ConfigDiagnostic> diagnostics) {
        if (state.getOrDefault(id, 0) != 0) return;
        state.put(id, 1);
        SkillDefinition definition = snapshot.skills().get(id);
        for (int i = 0; i < definition.entries().size(); i++) {
            SkillEntry entry = definition.entries().get(i);
            if (!localComponent(entry.mechanic().name(), "skill")) continue;
            String rawTarget = entry.mechanic().args().get("s");
            if (rawTarget == null) continue;
            SkillReference reference;
            try { reference = SkillReference.parse(rawTarget); }
            catch (IllegalArgumentException exception) { continue; }
            if (reference.namespace() == SkillReference.Namespace.MYTHIC) continue;
            String target = key(reference.id());
            if (!snapshot.skills().containsKey(target)) continue;
            if (state.getOrDefault(target, 0) == 1) {
                referenceError(diagnostics, sources.get(id), "skills[" + i + "]", "Nested skill cycle reaches: " + rawTarget);
            } else if (state.getOrDefault(target, 0) == 0) skillDfs(target, snapshot, sources, state, diagnostics);
        }
        state.put(id, 2);
    }

    private static void detectDropCycles(ConfigSnapshot snapshot, Map<String, Source> sources,
                                         List<ConfigDiagnostic> diagnostics) {
        Map<String, Integer> state = new HashMap<>();
        for (String id : snapshot.dropTableIds()) dropDfs(id, snapshot, sources, state, diagnostics);
    }

    private static void dropDfs(String id, ConfigSnapshot snapshot, Map<String, Source> sources,
                                Map<String, Integer> state, List<ConfigDiagnostic> diagnostics) {
        if (state.getOrDefault(id, 0) != 0) return;
        state.put(id, 1);
        DropTableDefinition definition = snapshot.drops().get(id);
        for (int i = 0; i < definition.entries().size(); i++) {
            if (!(definition.entries().get(i) instanceof DropTableDefinition.TableDrop nested)) continue;
            SkillReference reference;
            try { reference = SkillReference.parse(nested.table()); }
            catch (IllegalArgumentException exception) { continue; }
            if (reference.namespace() == SkillReference.Namespace.MYTHIC) continue;
            String target = key(reference.id());
            if (!snapshot.drops().containsKey(target)) continue;
            if (state.getOrDefault(target, 0) == 1) {
                referenceError(diagnostics, sources.get(id), "drops[" + i + "]", "Nested drop table cycle reaches: " + nested.table());
            } else if (state.getOrDefault(target, 0) == 0) dropDfs(target, snapshot, sources, state, diagnostics);
        }
        state.put(id, 2);
    }

    private static void referenceError(List<ConfigDiagnostic> diagnostics, Source source, String child, String message) {
        if (source != null) error(diagnostics, source.file(), source.root() + "." + child, message);
    }

    private static void error(List<ConfigDiagnostic> diagnostics, Path file, String path, String message) {
        diagnostics.add(new ConfigDiagnostic(ConfigDiagnostic.Severity.ERROR, file, path, message));
    }

    private static String key(String id) {
        return id.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean localComponent(String actual, String expected) {
        return actual.equalsIgnoreCase(expected) || actual.equalsIgnoreCase("ee:" + expected);
    }

    private static String message(Throwable throwable) {
        return throwable.getMessage() == null ? throwable.getClass().getSimpleName() : throwable.getMessage();
    }

    private record Source(Path file, String root) { }
    private record Loaded<T>(Map<String, T> values, Map<String, Source> sources) { }
}
