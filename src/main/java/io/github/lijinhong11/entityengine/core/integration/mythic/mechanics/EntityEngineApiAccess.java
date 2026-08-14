package io.github.lijinhong11.entityengine.core.integration.mythic.mechanics;

import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.lumine.mythic.api.skills.SkillMetadata;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.RegisteredServiceProvider;

final class EntityEngineApiAccess {
    private EntityEngineApiAccess() { }

    static EntityEngineApi api() {
        RegisteredServiceProvider<EntityEngineApi> registration = Bukkit.getServicesManager().getRegistration(EntityEngineApi.class);
        return registration == null ? null : registration.getProvider();
    }

    static Entity caster(SkillMetadata metadata) {
        return metadata.getCaster() == null || metadata.getCaster().getEntity() == null
                ? null : metadata.getCaster().getEntity().getBukkitEntity();
    }
}
