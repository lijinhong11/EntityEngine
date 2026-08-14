package io.github.lijinhong11.entityengine.core.integration.mythic.mechanics;

import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.*;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import org.bukkit.Location;

public final class EntityEngineSummonMechanic implements INoTargetSkill, ITargetedEntitySkill, ITargetedLocationSkill {
    private final String mob;
    private final int amount;

    public EntityEngineSummonMechanic(MythicMechanicLoadEvent event) {
        mob = event.getConfig().getString(new String[]{"mob", "type", "m"}, "");
        amount = event.getConfig().getInteger(new String[]{"amount", "a"}, 1);
        if (mob.isBlank() || amount < 1) throw new IllegalArgumentException("ee:mob requires mob=ID and amount>0");
    }

    @Override public ThreadSafetyLevel getThreadSafetyLevel() { return ThreadSafetyLevel.SYNC_ONLY; }
    @Override public SkillResult cast(SkillMetadata metadata) { return invoke(metadata, BukkitAdapter.adapt(metadata.getOrigin())); }
    @Override public SkillResult castAtEntity(SkillMetadata metadata, AbstractEntity target) { return invoke(metadata, BukkitAdapter.adapt(target.getLocation())); }
    @Override public SkillResult castAtLocation(SkillMetadata metadata, AbstractLocation target) { return invoke(metadata, BukkitAdapter.adapt(target)); }

    private SkillResult invoke(SkillMetadata metadata, Location location) {
        EntityEngineApi api = EntityEngineApiAccess.api();
        if (api == null || location == null) return SkillResult.ERROR;
        boolean success = false;
        for (int i = 0; i < amount; i++) success |= api.mobs().spawn(mob, location).isPresent();
        return success ? SkillResult.SUCCESS : SkillResult.ERROR;
    }
}
