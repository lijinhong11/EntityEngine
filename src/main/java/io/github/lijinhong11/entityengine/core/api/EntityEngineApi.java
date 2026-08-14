package io.github.lijinhong11.entityengine.core.api;

import io.github.lijinhong11.entityengine.core.config.ConfigSnapshot;

public interface EntityEngineApi {
    MobApi mobs();
    SkillApi skills();
    SpawnerApi spawners();
    TriggerZoneApi triggerZones();
    DropApi drops();
    SceneApi scenes();
    EncounterApi encounters();
    ConfigSnapshot configuration();
}
