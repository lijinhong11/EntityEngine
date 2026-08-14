package io.github.lijinhong11.entityengine.core.integration.mythic.components;

import io.github.lijinhong11.entityengine.core.skill.SkillRecursionGuard;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;

public final class EntityEngineMechanic implements INoTargetSkill {
    private final EntityEngineComponents.Call call;

    public EntityEngineMechanic(MythicMechanicLoadEvent event) { call = EntityEngineComponents.call(event.getConfig()); }
    @Override public ThreadSafetyLevel getThreadSafetyLevel() { return ThreadSafetyLevel.SYNC_ONLY; }

    @Override public SkillResult cast(SkillMetadata metadata) {
        if (!SkillRecursionGuard.enter()) return SkillResult.ERROR;
        try {
            return EntityEngineComponents.mechanic(call).execute(EntityEngineComponents.context(metadata, "target"))
                    == io.github.lijinhong11.entityengine.core.skill.SkillResult.SUCCESS
                    ? SkillResult.SUCCESS : SkillResult.ERROR;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            return SkillResult.ERROR;
        } finally { SkillRecursionGuard.exit(); }
    }
}
