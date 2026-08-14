package io.github.lijinhong11.entityengine.core.bootstrap;

import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.github.lijinhong11.entityengine.core.api.SceneApi;
import io.github.lijinhong11.entityengine.core.api.MobApi;
import io.github.lijinhong11.entityengine.core.api.SkillApi;
import io.github.lijinhong11.entityengine.core.api.SpawnerApi;
import io.github.lijinhong11.entityengine.core.api.DropApi;
import io.github.lijinhong11.entityengine.core.api.EncounterApi;
import io.github.lijinhong11.entityengine.core.api.TriggerZoneApi;
import io.github.lijinhong11.entityengine.core.config.ConfigSnapshot;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;

import java.util.Objects;

final class CoreEntityEngineApi implements EntityEngineApi {
    private final DefinitionRegistry definitions;
    private final MobApi mobs;
    private final SkillApi skills;
    private final SpawnerApi spawners;
    private final SceneApi scenes;
    private final DropApi drops;
    private final EncounterApi encounters;
    private final TriggerZoneApi triggerZones;

    CoreEntityEngineApi(DefinitionRegistry definitions, MobApi mobs, SkillApi skills,
                        SpawnerApi spawners, SceneApi scenes, DropApi drops, EncounterApi encounters, TriggerZoneApi triggerZones) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.mobs = Objects.requireNonNull(mobs, "mobs");
        this.skills = Objects.requireNonNull(skills, "skills");
        this.spawners = Objects.requireNonNull(spawners, "spawners");
        this.scenes = Objects.requireNonNull(scenes, "scenes");
        this.drops = Objects.requireNonNull(drops, "drops");
        this.encounters = Objects.requireNonNull(encounters, "encounters");
        this.triggerZones = Objects.requireNonNull(triggerZones, "triggerZones");
    }

    @Override public MobApi mobs() { return mobs; }
    @Override public SkillApi skills() { return skills; }
    @Override public SpawnerApi spawners() { return spawners; }
    @Override public SceneApi scenes() { return scenes; }
    @Override public DropApi drops() { return drops; }
    @Override public EncounterApi encounters() { return encounters; }
    @Override public TriggerZoneApi triggerZones() { return triggerZones; }
    @Override public ConfigSnapshot configuration() { return definitions.snapshot(); }
}
