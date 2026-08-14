package io.github.lijinhong11.entityengine.core.integration.mythic.mechanics;

import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;

import java.util.Locale;

public final class EntityEngineTriggerSpawnerMechanic implements INoTargetSkill {
    private final String spawner;
    private final Action action;

    public EntityEngineTriggerSpawnerMechanic(MythicMechanicLoadEvent event) {
        spawner = event.getConfig().getString(new String[]{"spawner", "name", "s"}, "");
        if (spawner.isBlank()) throw new IllegalArgumentException("ee:spawner requires spawner=ID");
        try { action = Action.valueOf(event.getConfig().getString("action", "trigger").toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException exception) { throw new IllegalArgumentException("ee:spawner action must be trigger, enable, or disable"); }
    }

    @Override public ThreadSafetyLevel getThreadSafetyLevel() { return ThreadSafetyLevel.SYNC_ONLY; }
    @Override public SkillResult cast(SkillMetadata metadata) {
        EntityEngineApi api = EntityEngineApiAccess.api();
        if (api == null) return SkillResult.ERROR;
        boolean success = switch (action) {
            case TRIGGER -> api.spawners().trigger(spawner);
            case ENABLE -> api.spawners().enable(spawner);
            case DISABLE -> api.spawners().disable(spawner);
        };
        return success ? SkillResult.SUCCESS : SkillResult.ERROR;
    }

    private enum Action { TRIGGER, ENABLE, DISABLE }
}
