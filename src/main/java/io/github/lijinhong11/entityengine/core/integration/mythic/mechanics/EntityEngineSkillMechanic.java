package io.github.lijinhong11.entityengine.core.integration.mythic.mechanics;

import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.github.lijinhong11.entityengine.core.api.SkillApi;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.INoTargetSkill;
import io.lumine.mythic.api.skills.ISkillMechanic;
import io.lumine.mythic.api.skills.ITargetedEntitySkill;
import io.lumine.mythic.api.skills.ITargetedLocationSkill;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.SkillResult;
import io.lumine.mythic.api.skills.ThreadSafetyLevel;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.events.MythicMechanicLoadEvent;
import io.lumine.mythic.core.utils.annotations.MythicMechanic;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Map;

/** MythicMobs entry point for casting an EntityEngine shared skill. */
@MythicMechanic(name = "ee:skill", aliases = {})
public final class EntityEngineSkillMechanic implements INoTargetSkill, ITargetedEntitySkill, ITargetedLocationSkill {
    private final String skillId;

    public EntityEngineSkillMechanic(MythicMechanicLoadEvent event) {
        MythicLineConfig config = event.getConfig();
        String id = config.getString(new String[]{"skill", "s"}, "");
        if (id.isBlank()) throw new IllegalArgumentException("ee:skill requires s=ID");
        skillId = id;
    }

    @Override public ThreadSafetyLevel getThreadSafetyLevel() { return ThreadSafetyLevel.SYNC_ONLY; }

    @Override public SkillResult cast(SkillMetadata metadata) { return invoke(metadata, null, null); }

    @Override public SkillResult castAtEntity(SkillMetadata metadata, AbstractEntity target) {
        return invoke(metadata, target == null ? null : target.getBukkitEntity(), null);
    }

    @Override public SkillResult castAtLocation(SkillMetadata metadata, AbstractLocation target) {
        return invoke(metadata, null, target == null ? null : BukkitAdapter.adapt(target));
    }

    private SkillResult invoke(SkillMetadata metadata, Entity target, Location location) {
        Entity casterEntity = metadata.getCaster() == null || metadata.getCaster().getEntity() == null
                ? null : metadata.getCaster().getEntity().getBukkitEntity();
        if (!(casterEntity instanceof LivingEntity caster)) return SkillResult.ERROR;
        Entity trigger = metadata.getTrigger() == null ? null : metadata.getTrigger().getBukkitEntity();
        Location origin = location == null ? BukkitAdapter.adapt(metadata.getOrigin()) : location;
        RegisteredServiceProvider<EntityEngineApi> registration = caster.getServer().getServicesManager()
                .getRegistration(EntityEngineApi.class);
        if (registration == null) return SkillResult.ERROR;
        SkillApi api = registration.getProvider().skills();
        Object depth = metadata.getMetadata("__entityengine_bridge_depth").orElse(0);
        return api.cast(skillId, new SkillApi.SkillContext(caster, target, origin, trigger,
                        Map.of("__entityengine_bridge_depth", depth)))
                ? SkillResult.SUCCESS : SkillResult.ERROR;
    }
}
