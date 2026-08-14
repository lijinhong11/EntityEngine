package io.github.lijinhong11.entityengine.core.api;

import org.bukkit.Location;
import org.bukkit.entity.Entity;

public record DropContext(Entity caster, Entity trigger, Location location) {
    public DropContext {
        if (location == null || location.getWorld() == null) throw new IllegalArgumentException("Drop location must have a world");
    }
}
