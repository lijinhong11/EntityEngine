package io.github.lijinhong11.entityengine.core.api;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Main-thread-only API for configured physical zones and plugin-owned runtime zones. */
public interface TriggerZoneApi {
    Set<String> ids();
    Optional<ZoneSpec> definition(String id);
    Collection<ZoneState> active();
    Optional<ZoneState> state(String id);
    Registration register(Plugin owner, String localId, ZoneSpec spec);
    void unregisterAll(Plugin owner);
    boolean pulse(String zoneId, Player player);
    boolean enter(String zoneId, Player player);
    boolean leave(String zoneId, Player player);

    enum TriggerPolicy { OCCUPANCY, EACH_PLAYER }

    enum SpawnerActionType { ENABLE, DISABLE, TRIGGER }

    record SpawnerAction(String spawner, SpawnerActionType action) {
        public SpawnerAction {
            spawner = required(spawner, "spawner");
            action = Objects.requireNonNull(action, "action");
        }
    }

    record ZoneActions(List<SpawnerAction> onEnter, List<SpawnerAction> onExit) {
        public ZoneActions {
            onEnter = List.copyOf(Objects.requireNonNull(onEnter, "onEnter"));
            onExit = List.copyOf(Objects.requireNonNull(onExit, "onExit"));
            if (onEnter.isEmpty() && onExit.isEmpty()) {
                throw new IllegalArgumentException("A trigger zone requires at least one action");
            }
        }
    }

    sealed interface ZoneSpec permits PointRadius, Cuboid, LogicalPoint {
        TriggerPolicy policy();
        ZoneActions actions();
    }

    record PointRadius(String world, double x, double y, double z, double radius,
                       TriggerPolicy policy, ZoneActions actions) implements ZoneSpec {
        public PointRadius {
            world = required(world, "world");
            finite(x, "x"); finite(y, "y"); finite(z, "z"); finite(radius, "radius");
            if (radius <= 0) throw new IllegalArgumentException("radius must be positive");
            policy = Objects.requireNonNull(policy, "policy");
            actions = Objects.requireNonNull(actions, "actions");
        }
    }

    record Cuboid(String world, double minX, double minY, double minZ,
                   double maxX, double maxY, double maxZ,
                   TriggerPolicy policy, ZoneActions actions) implements ZoneSpec {
        public Cuboid {
            world = required(world, "world");
            finite(minX, "minX"); finite(minY, "minY"); finite(minZ, "minZ");
            finite(maxX, "maxX"); finite(maxY, "maxY"); finite(maxZ, "maxZ");
            double oldMinX = minX, oldMinY = minY, oldMinZ = minZ;
            minX = Math.min(oldMinX, maxX); minY = Math.min(oldMinY, maxY); minZ = Math.min(oldMinZ, maxZ);
            maxX = Math.max(oldMinX, maxX); maxY = Math.max(oldMinY, maxY); maxZ = Math.max(oldMinZ, maxZ);
            policy = Objects.requireNonNull(policy, "policy");
            actions = Objects.requireNonNull(actions, "actions");
        }
    }

    record LogicalPoint(TriggerPolicy policy, ZoneActions actions) implements ZoneSpec {
        public LogicalPoint {
            policy = Objects.requireNonNull(policy, "policy");
            actions = Objects.requireNonNull(actions, "actions");
        }
    }

    record ZoneState(String id, Set<UUID> occupants) {
        public ZoneState {
            id = required(id, "id");
            occupants = Set.copyOf(Objects.requireNonNull(occupants, "occupants"));
        }
    }

    interface Registration extends AutoCloseable {
        String id();
        @Override void close();
    }

    private static String required(String value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isBlank()) throw new IllegalArgumentException(name + " must not be blank");
        return value.trim();
    }

    private static void finite(double value, String name) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException(name + " must be finite");
    }
}
