package io.github.lijinhong11.entityengine.core.trigger;

import io.github.lijinhong11.entityengine.core.api.SpawnerApi;
import io.github.lijinhong11.entityengine.core.api.TriggerZoneApi;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.model.TriggerZoneDefinition;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.HashSet;
import java.util.TreeSet;
import java.util.UUID;

import static io.github.lijinhong11.entityengine.core.api.TriggerZoneApi.*;

public final class TriggerZoneService implements TriggerZoneApi, Listener {
    private final JavaPlugin plugin;
    private final DefinitionRegistry definitions;
    private final SpawnerApi spawners;
    private final Map<String, Zone> configured = new LinkedHashMap<>();
    private final Map<String, RuntimeRegistration> runtime = new LinkedHashMap<>();
    private BukkitTask task;
    private boolean stopped;
    private long nextToken;

    public TriggerZoneService(JavaPlugin plugin, DefinitionRegistry definitions, SpawnerApi spawners) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.spawners = Objects.requireNonNull(spawners, "spawners");
        requireMainThread();
        try {
            Bukkit.getPluginManager().registerEvents(this, plugin);
            reload();
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
        } catch (RuntimeException | LinkageError exception) {
            if (task != null) task.cancel();
            org.bukkit.event.HandlerList.unregisterAll(this);
            throw exception;
        }
    }

    public void reload() {
        requireMainThread();
        if (stopped) return;
        Map<String, Zone> replacement = new LinkedHashMap<>();
        for (TriggerZoneDefinition definition : definitions.snapshot().triggerZones().values()) {
            Zone zone = new Zone("ee:" + definition.id(), definition.spec());
            seed(zone);
            replacement.put(key(zone.id), zone);
        }
        configured.clear();
        configured.putAll(replacement);
    }

    @Override public Set<String> ids() {
        requireMainThread();
        TreeSet<String> ids = new TreeSet<>();
        configured.values().forEach(zone -> ids.add(zone.id));
        runtime.values().forEach(registration -> ids.add(registration.zone.id));
        return Collections.unmodifiableSet(ids);
    }

    @Override public java.util.Optional<ZoneSpec> definition(String id) {
        requireMainThread();
        Zone zone = resolve(id);
        return zone == null ? java.util.Optional.empty() : java.util.Optional.of(zone.spec);
    }

    @Override public Collection<ZoneState> active() {
        requireMainThread();
        ArrayList<ZoneState> result = new ArrayList<>();
        for (Zone zone : all()) if (!zone.occupants.isEmpty()) result.add(view(zone));
        return List.copyOf(result);
    }

    @Override public java.util.Optional<ZoneState> state(String id) {
        requireMainThread();
        Zone zone = resolve(id);
        return zone == null ? java.util.Optional.empty() : java.util.Optional.of(view(zone));
    }

    @Override public Registration register(Plugin owner, String localId, ZoneSpec spec) {
        requireMainThread();
        if (stopped) throw new IllegalStateException("Trigger zone service is stopped");
        Objects.requireNonNull(owner, "owner");
        if (!owner.isEnabled()) throw new IllegalStateException("Trigger zone owner must be enabled");
        String namespace = sanitize(owner.getName());
        if (namespace.isBlank()) throw new IllegalArgumentException("Plugin name does not produce a valid namespace");
        if (namespace.equals("ee") || namespace.equals("mm")) throw new IllegalArgumentException("Plugin namespace is reserved: " + namespace);
        String local = key(localId);
        if (!local.matches("[a-z0-9][a-z0-9_-]*")) throw new IllegalArgumentException("localId must be unqualified and contain only letters, digits, underscores, or hyphens");
        String id = namespace + ":" + local;
        if (configured.containsKey(id) || runtime.containsKey(id)) throw new IllegalArgumentException("Trigger zone already exists: " + id);
        validateActions(spec);
        RuntimeRegistration registration = new RuntimeRegistration(owner, id, ++nextToken);
        Zone zone = new Zone(id, Objects.requireNonNull(spec, "spec"));
        seed(zone);
        registration.zone = zone;
        runtime.put(id, registration);
        return registration;
    }

    @Override public void unregisterAll(Plugin owner) {
        requireMainThread();
        Objects.requireNonNull(owner, "owner");
        runtime.entrySet().removeIf(entry -> entry.getValue().owner == owner);
    }

    @Override public boolean pulse(String zoneId, Player player) {
        requireMainThread();
        Zone zone = resolve(zoneId);
        Objects.requireNonNull(player, "player");
        if (zone == null) return false;
        run(zone.spec.actions().onEnter(), player);
        run(zone.spec.actions().onExit(), player);
        return true;
    }

    @Override public boolean enter(String zoneId, Player player) { return logicalTransition(zoneId, player, true); }
    @Override public boolean leave(String zoneId, Player player) { return logicalTransition(zoneId, player, false); }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        requireMainThread();
        removeFromLogicalZones(event.getPlayer());
    }

    @EventHandler public void onDeath(PlayerDeathEvent event) { removeFromLogicalZones(event.getEntity()); }

    @EventHandler public void onWorldChange(PlayerChangedWorldEvent event) { removeFromLogicalZones(event.getPlayer()); }

    @EventHandler public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) unregisterAll(event.getPlugin());
    }

    public void shutdown() {
        requireMainThread();
        if (stopped) return;
        stopped = true;
        if (task != null) task.cancel();
        task = null; runtime.clear(); configured.clear();
        org.bukkit.event.HandlerList.unregisterAll(this);
    }

    private boolean logicalTransition(String id, Player player, boolean entering) {
        requireMainThread();
        Objects.requireNonNull(player, "player");
        Zone zone = resolve(id);
        if (zone == null || !(zone.spec instanceof LogicalPoint)) return false;
        boolean changed = entering ? zone.occupants.add(player.getUniqueId()) : zone.occupants.remove(player.getUniqueId());
        if (!changed) return true;
        if (zone.spec.policy() == TriggerPolicy.EACH_PLAYER) run(entering ? zone.spec.actions().onEnter() : zone.spec.actions().onExit(), player);
        else if (entering && zone.occupants.size() == 1) run(zone.spec.actions().onEnter(), player);
        else if (!entering && zone.occupants.isEmpty()) run(zone.spec.actions().onExit(), player);
        return true;
    }

    private void removeFromLogicalZones(Player player) {
        requireMainThread();
        UUID id = player.getUniqueId();
        for (Zone zone : all()) {
            if (!(zone.spec instanceof LogicalPoint) || !zone.occupants.remove(id)) continue;
            if (zone.spec.policy() == TriggerPolicy.EACH_PLAYER || zone.occupants.isEmpty()) {
                run(zone.spec.actions().onExit(), player);
            }
        }
    }

    private void tick() {
        if (stopped) return;
        for (Zone zone : all()) {
            if (zone.spec instanceof LogicalPoint) continue;
            Map<UUID, Player> players = new LinkedHashMap<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (eligible(player) && inside(zone.spec, player.getLocation())) players.put(player.getUniqueId(), player);
            }
            Set<UUID> previous = Set.copyOf(zone.occupants);
            Set<UUID> next = players.keySet();
            if (previous.equals(next)) continue;
            zone.occupants.clear(); zone.occupants.addAll(next);
            if (zone.spec.policy() == TriggerPolicy.OCCUPANCY) {
                if (previous.isEmpty() && !next.isEmpty()) run(zone.spec.actions().onEnter(), players.values().iterator().next());
                else if (!previous.isEmpty() && next.isEmpty()) run(zone.spec.actions().onExit(), null);
                continue;
            }
            for (UUID id : next) if (!previous.contains(id)) run(zone.spec.actions().onEnter(), players.get(id));
            for (UUID id : previous) if (!next.contains(id)) run(zone.spec.actions().onExit(), Bukkit.getPlayer(id));
        }
    }

    private void run(Collection<SpawnerAction> actions, Player player) {
        for (SpawnerAction action : actions) {
            try {
                switch (action.action()) {
                    case ENABLE -> spawners.enable(action.spawner());
                    case DISABLE -> spawners.disable(action.spawner());
                    case TRIGGER -> spawners.trigger(action.spawner());
                }
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Trigger zone spawner action failed for " + action.spawner() + ": " + exception.getMessage());
            }
        }
    }

    private void seed(Zone zone) {
        if (zone.spec instanceof LogicalPoint) return;
        for (Player player : Bukkit.getOnlinePlayers()) if (eligible(player) && inside(zone.spec, player.getLocation())) zone.occupants.add(player.getUniqueId());
    }

    private void validateActions(ZoneSpec spec) {
        Objects.requireNonNull(spec, "spec");
        for (SpawnerAction action : spec.actions().onEnter()) validateAction(action);
        for (SpawnerAction action : spec.actions().onExit()) validateAction(action);
    }

    private void validateAction(SpawnerAction action) {
        if (!spawners.exists(action.spawner())) throw new IllegalArgumentException("Unknown spawner: " + action.spawner());
    }

    private static boolean inside(ZoneSpec spec, Location location) {
        if (!location.getWorld().getName().equalsIgnoreCase(spec instanceof PointRadius p ? p.world() : ((Cuboid) spec).world())) return false;
        if (spec instanceof PointRadius p) return location.distanceSquared(new Location(location.getWorld(), p.x(), p.y(), p.z())) <= p.radius() * p.radius();
        Cuboid c = (Cuboid) spec;
        return location.getX() >= c.minX() && location.getX() <= c.maxX() && location.getY() >= c.minY() && location.getY() <= c.maxY()
                && location.getZ() >= c.minZ() && location.getZ() <= c.maxZ();
    }

    private static boolean eligible(Player player) {
        return player != null && player.isOnline() && player.isValid() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR;
    }

    private Zone resolve(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String normalized = key(raw);
        if (!normalized.contains(":")) normalized = "ee:" + normalized;
        Zone configuredZone = configured.get(normalized);
        if (configuredZone != null) return configuredZone;
        RuntimeRegistration registration = runtime.get(normalized);
        return registration == null ? null : registration.zone;
    }

    private Collection<Zone> all() {
        ArrayList<Zone> zones = new ArrayList<>(configured.values());
        runtime.values().stream().map(registration -> registration.zone).forEach(zones::add);
        return zones;
    }

    private static ZoneState view(Zone zone) { return new ZoneState(zone.id, zone.occupants); }
    private static String key(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
    private static String sanitize(String value) { return key(value).replaceAll("[^a-z0-9_-]", "-").replaceAll("-+", "-"); }
    private static void requireMainThread() { if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("TriggerZoneApi must be used on the server thread"); }

    private static final class Zone {
        private final String id; private final ZoneSpec spec; private final Set<UUID> occupants = new HashSet<>();
        private Zone(String id, ZoneSpec spec) { this.id = id; this.spec = spec; }
    }
    private final class RuntimeRegistration implements Registration {
        private final Plugin owner; private final String id; private final long generation; private Zone zone; private boolean closed;
        private RuntimeRegistration(Plugin owner, String id, long generation) { this.owner = owner; this.id = id; this.generation = generation; }
        @Override public String id() { return id; }
        @Override public void close() {
            requireMainThread();
            if (closed) return;
            closed = true;
            RuntimeRegistration current = runtime.get(id);
            if (current != null && current.generation == generation) runtime.remove(id);
        }
    }

}
