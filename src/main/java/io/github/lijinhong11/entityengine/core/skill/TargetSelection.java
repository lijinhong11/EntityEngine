package io.github.lijinhong11.entityengine.core.skill;

import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Entity and location targets selected for an entry. */
public record TargetSelection(List<Entity> entities, List<Location> locations) {
    public static final TargetSelection EMPTY = new TargetSelection(List.of(), List.of());

    public TargetSelection {
        entities = List.copyOf(Objects.requireNonNull(entities, "entities"));
        List<Location> copy = new ArrayList<>();
        for (Location location : Objects.requireNonNull(locations, "locations")) copy.add(location.clone());
        locations = List.copyOf(copy);
    }

    public static TargetSelection entities(List<? extends Entity> entities) {
        return new TargetSelection(List.copyOf(entities), List.of());
    }

    public static TargetSelection location(Location location) {
        return new TargetSelection(List.of(), List.of(location));
    }

    public boolean isEmpty() { return entities.isEmpty() && locations.isEmpty(); }
}
