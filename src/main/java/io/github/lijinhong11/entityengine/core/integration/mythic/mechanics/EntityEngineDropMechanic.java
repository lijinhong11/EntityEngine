package io.github.lijinhong11.entityengine.core.integration.mythic.mechanics;

import io.github.lijinhong11.entityengine.core.api.DropApi;
import io.github.lijinhong11.entityengine.core.api.DropContext;
import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.github.lijinhong11.entityengine.core.skill.SkillRecursionGuard;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.skills.*;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

/** A mechanic, rather than a custom drop, so shared tables receive an explicit target location. */
public final class EntityEngineDropMechanic implements INoTargetSkill, ITargetedEntitySkill, ITargetedLocationSkill {
    private final String table;

    public EntityEngineDropMechanic(MythicMechanicLoadEvent event) {
        table = event.getConfig().getString(new String[]{"table", "drop", "d"}, "");
        if (table.isBlank()) throw new IllegalArgumentException("ee:drop requires table=ID");
    }

    @Override public ThreadSafetyLevel getThreadSafetyLevel() { return ThreadSafetyLevel.SYNC_ONLY; }
    @Override public SkillResult cast(SkillMetadata metadata) { return invoke(metadata, BukkitAdapter.adapt(metadata.getOrigin())); }
    @Override public SkillResult castAtEntity(SkillMetadata metadata, AbstractEntity target) { return invoke(metadata, BukkitAdapter.adapt(target.getLocation())); }
    @Override public SkillResult castAtLocation(SkillMetadata metadata, AbstractLocation target) { return invoke(metadata, BukkitAdapter.adapt(target)); }

    private SkillResult invoke(SkillMetadata metadata, Location location) {
        EntityEngineApi api = EntityEngineApiAccess.api();
        Entity caster = EntityEngineApiAccess.caster(metadata);
        Entity trigger = metadata.getTrigger() == null ? null : metadata.getTrigger().getBukkitEntity();
        if (api == null || location == null || !SkillRecursionGuard.enter()) return SkillResult.ERROR;
        try { return api.drops().drop(table, new DropContext(caster, trigger, location)) ? SkillResult.SUCCESS : SkillResult.ERROR; }
        finally { SkillRecursionGuard.exit(); }
    }
}
