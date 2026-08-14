package io.github.lijinhong11.entityengine.core.api;

import io.github.lijinhong11.entityengine.core.model.SkillDefinition;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;

import java.util.Optional;
import java.util.Set;
import java.util.Map;

public interface SkillApi {
    Set<String> ids();
    Optional<SkillDefinition> definition(String id);
    boolean cast(String id, SkillContext context);
    default boolean exists(String id) { return ids().stream().anyMatch(value -> value.equalsIgnoreCase(id)); }

    record SkillContext(LivingEntity caster, Entity target, Location origin, Entity trigger, Map<String, Object> variables) {
        public SkillContext(LivingEntity caster, Entity target, Location origin) { this(caster, target, origin, null, Map.of()); }
        public SkillContext(LivingEntity caster, Entity target, Location origin, Entity trigger) { this(caster, target, origin, trigger, Map.of()); }
    }
}
