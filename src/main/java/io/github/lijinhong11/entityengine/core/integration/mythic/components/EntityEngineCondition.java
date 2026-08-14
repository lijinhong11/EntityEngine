package io.github.lijinhong11.entityengine.core.integration.mythic.components;

import io.github.lijinhong11.entityengine.core.skill.SkillRecursionGuard;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.conditions.ISkillMetaCondition;
import io.lumine.mythic.bukkit.events.MythicConditionLoadEvent;

public final class EntityEngineCondition implements ISkillMetaCondition {
    private final EntityEngineComponents.Call call;
    private final String subject;

    public EntityEngineCondition(MythicConditionLoadEvent event) {
        call = EntityEngineComponents.call(event.getConfig());
        subject = event.getConfig().getString("subject", "target");
    }

    @Override public boolean check(SkillMetadata metadata) {
        if (!SkillRecursionGuard.enter()) return false;
        try { return EntityEngineComponents.condition(call).test(EntityEngineComponents.context(metadata, subject)); }
        catch (IllegalArgumentException | IllegalStateException exception) { return false; }
        finally { SkillRecursionGuard.exit(); }
    }
}
