package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import io.github.lijinhong11.entityengine.core.api.SceneApi;
import io.github.lijinhong11.entityengine.core.api.SkillApi;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import io.github.lijinhong11.mittellib.utils.components.ComponentUtils;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.HashSet;
import java.util.concurrent.ThreadLocalRandom;

public final class SceneService implements SceneApi {
    private final JavaPlugin plugin;
    private final DefinitionRegistry definitions;
    private final Map<UUID, SceneSession> sessions = new HashMap<>();
    private final Set<BukkitTask> continuationTasks = new HashSet<>();
    private final SceneAdapterRegistry adapters;
    private final PacketEntityRenderer renderer;
    private final SceneActionRegistry actions;
    private final PacketInteractionListener packetListener;
    private final PacketListenerCommon packetListenerHandle;
    private final ScenePlayerListener playerListener;
    private final BukkitTask updateTask;
    private boolean shutdown;

    public SceneService(JavaPlugin plugin, DefinitionRegistry definitions, SkillApi skills) {
        this.plugin = java.util.Objects.requireNonNull(plugin, "plugin");
        this.definitions = java.util.Objects.requireNonNull(definitions, "definitions");
        adapters = new SceneAdapterRegistry(plugin.getLogger());
        renderer = new PacketEntityRenderer(adapters);
        actions = new SceneActionRegistry(plugin, skills);
        playerListener = new ScenePlayerListener(this);
        packetListener = new PacketInteractionListener(this);
        Bukkit.getPluginManager().registerEvents(playerListener, plugin);
        packetListenerHandle = PacketEvents.getAPI().getEventManager().registerListener(
                packetListener, PacketListenerPriority.NORMAL);
        updateTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 0L, 2L);
    }

    public SceneActionRegistry actions() { return actions; }
    public SceneAdapterRegistry adapters() { return adapters; }

    @Override public Set<String> ids() { return definitions.snapshot().sceneIds(); }
    @Override public Optional<SceneDefinition> definition(String id) { return definitions.snapshot().scene(id); }

    @Override
    public boolean show(String id, Player player) {
        return show(id, player, null, Map.of(), true);
    }

    public boolean showOwned(String id, Player player, UUID owner, Map<String, Object> variables, boolean replace) {
        if (shutdown || player == null || owner == null) return false;
        return show(id, player, owner, variables, replace);
    }

    private boolean show(String id, Player player, UUID owner, Map<String, Object> variables, boolean replace) {
        if (shutdown || player == null) return false;
        SceneDefinition definition = definition(id).orElse(null);
        if (definition == null) return false;
        if (!replace && session(player) != null) return false;
        close(player);
        SceneSession session = new SceneSession(player, definition, owner, Map.copyOf(variables));
        sessions.put(player.getUniqueId(), session);
        try {
            for (SceneDefinition.SceneEntityDefinition entity : definition.entities().values()) {
                Location location = location(session, entity);
                session.add(renderer.spawn(player, entity, location));
            }
            session.movementLockOwned(definition.freezePlayer());
            return true;
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Failed to show scene " + definition.id() + " to " + player.getName() + ": " + exception.getMessage());
            close(player);
            return false;
        }
    }

    @Override
    public boolean hide(String id, Player player) {
        SceneSession session = session(player);
        if (session == null || !session.definition().id().equalsIgnoreCase(id)) return false;
        close(player);
        return true;
    }

    @Override
    public boolean isVisible(String id, Player player) {
        SceneSession session = session(player);
        return session != null && session.open() && session.definition().id().equalsIgnoreCase(id);
    }

    public boolean close(Player player) {
        if (player == null) return false;
        SceneSession session = sessions.remove(player.getUniqueId());
        if (session == null) return false;
        session.close();
        renderer.destroy(player, session.handles().values());
        session.movementLockOwned(false);
        return true;
    }

    public Optional<SceneSession> sessionOf(Player player) { return Optional.ofNullable(session(player)); }

    public void reload() {
        for (SceneSession session : new ArrayList<>(sessions.values())) close(session.player());
    }

    public boolean setText(Player player, String stableId, String text) {
        SceneSession session = session(player);
        SceneSession.EntityHandle handle = session == null ? null : session.handle(stableId);
        if (handle == null || handle.definition().type() != org.bukkit.entity.EntityType.TEXT_DISPLAY) return false;
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, new WrapperPlayServerEntityMetadata(handle.networkId(),
                java.util.List.of(new EntityData<>(23, EntityDataTypes.ADV_COMPONENT, ComponentUtils.deserialize(text)))));
        return true;
    }

    public boolean isOwned(Player player, UUID owner) {
        SceneSession session = session(player);
        return owner != null && session != null && owner.equals(session.owner());
    }

    public boolean setTextOwned(Player player, UUID owner, String stableId, String text) {
        return isOwned(player, owner) && setText(player, stableId, text);
    }

    public boolean closeOwned(Player player, UUID owner) {
        if (!isOwned(player, owner)) return false;
        return close(player);
    }

    @Override
    public Optional<Map<String, Object>> variables(Player player) {
        SceneSession session = session(player);
        return session == null ? Optional.empty() : Optional.of(java.util.Collections.unmodifiableMap(session.variables()));
    }

    boolean hasEntity(Player player, int networkId) {
        SceneSession session = session(player);
        return session != null && session.handle(networkId) != null;
    }

    void interact(Player player, int networkId, SceneDefinition.ClickType click) {
        SceneSession session = session(player);
        SceneSession.EntityHandle handle = session == null ? null : session.handle(networkId);
        if (handle == null) return;
        actions.execute(this, session, handle, handle.definition().actions().getOrDefault(click, java.util.List.of()), () -> { });
    }

    boolean isMovementLocked(Player player) {
        SceneSession session = session(player);
        return session != null && session.movementLockOwned();
    }

    public void shutdown() {
        if (shutdown) return;
        shutdown = true;
        updateTask.cancel();
        for (BukkitTask task : new ArrayList<>(continuationTasks)) task.cancel();
        continuationTasks.clear();
        reload();
        HandlerList.unregisterAll(playerListener);
        PacketEvents.getAPI().getEventManager().unregisterListener(packetListenerHandle);
    }

    private SceneSession session(Player player) {
        return player == null ? null : sessions.get(player.getUniqueId());
    }

    void dispatch(Runnable action) {
        if (!shutdown) schedule(action, 0L);
    }

    void delay(Runnable action, long ticks) {
        if (!shutdown) schedule(action, ticks);
    }

    private void schedule(Runnable action, long ticks) {
        BukkitTask[] handle = new BukkitTask[1];
        handle[0] = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            continuationTasks.remove(handle[0]);
            if (!shutdown) action.run();
        }, ticks);
        continuationTasks.add(handle[0]);
    }

    private void tick() {
        long tick = Bukkit.getCurrentTick();
        for (SceneSession session : new ArrayList<>(sessions.values())) {
            Player player = session.player();
            if (!player.isOnline()) {
                close(player);
                continue;
            }
            for (SceneSession.EntityHandle handle : session.handles().values()) {
                SceneDefinition.SceneEntityDefinition entity = handle.definition();
                boolean updates = session.definition().mode() == SceneDefinition.Mode.UI
                        ? session.definition().followView() : entity.move();
                if (updates) {
                    Location location = location(session, entity);
                    renderer.teleport(player, handle, location);
                    renderer.rotation(player, handle, location.getYaw(), location.getPitch());
                }
                tickBehaviors(session, handle, tick);
            }
        }
    }

    private void tickBehaviors(SceneSession session, SceneSession.EntityHandle handle, long tick) {
        java.util.List<SceneDefinition.SceneBehaviorDefinition> behaviors = handle.definition().behaviors();
        for (int i = 0; i < behaviors.size(); i++) {
            SceneDefinition.SceneBehaviorDefinition behavior = behaviors.get(i);
            String key = handle.definition().id().toLowerCase(Locale.ROOT) + ":" + i;
            SceneSession.BehaviorState state = session.behaviorStates().computeIfAbsent(key, ignored -> new SceneSession.BehaviorState(tick));
            if (state.running || !fires(session, handle, behavior, state, tick)) continue;
            state.running = true;
            actions.execute(this, session, handle, behavior.actions(), () -> state.running = false);
        }
    }

    private boolean fires(SceneSession session, SceneSession.EntityHandle handle,
                          SceneDefinition.SceneBehaviorDefinition behavior, SceneSession.BehaviorState state, long tick) {
        return switch (behavior.trigger()) {
            case "interval" -> {
                long interval = Math.max(1, longArg(behavior.args(), "ticks", 20));
                if (tick - state.lastFire < interval) yield false;
                state.lastFire = tick;
                yield true;
            }
            case "random" -> ThreadLocalRandom.current().nextDouble() < doubleArg(behavior.args(), "chance", 0);
            case "proximity" -> {
                double range = Math.max(0, doubleArg(behavior.args(), "range", 0));
                boolean inside = handle.location().getWorld() == session.player().getWorld()
                        && handle.location().distanceSquared(session.player().getLocation()) <= range * range;
                boolean fire = inside != state.inside && (inside ? boolArg(behavior.args(), "enter", true)
                        : boolArg(behavior.args(), "leave", true));
                state.inside = inside;
                yield fire;
            }
            default -> false;
        };
    }

    private static Location location(SceneSession session, SceneDefinition.SceneEntityDefinition entity) {
        Player player = session.player();
        if (session.definition().mode() == SceneDefinition.Mode.UI) {
            Location eye = player.getEyeLocation();
            Vector forward = eye.getDirection().normalize();
            Vector right = new Vector(-forward.getZ(), 0, forward.getX());
            if (right.lengthSquared() < 1.0E-8) right = new Vector(1, 0, 0); else right.normalize();
            Vector up = right.clone().crossProduct(forward).normalize();
            Vector offset = entity.offset();
            Location result = eye.add(forward.clone().multiply(session.definition().distance() + offset.getZ()))
                    .add(right.multiply(offset.getX())).add(up.multiply(offset.getY()));
            result.setYaw(eye.getYaw() + entity.yaw());
            result.setPitch(eye.getPitch() + entity.pitch());
            orient(result, eye, entity);
            return result;
        }
        Location base = entity.move() ? player.getLocation() : session.spawnLocation();
        Vector offset = entity.offset();
        double radians = Math.toRadians(base.getYaw());
        double x = offset.getX() * Math.cos(radians) - offset.getZ() * Math.sin(radians);
        double z = offset.getX() * Math.sin(radians) + offset.getZ() * Math.cos(radians);
        Location result = base.add(x, offset.getY(), z);
        result.setYaw(base.getYaw() + entity.yaw());
        result.setPitch(entity.pitch());
        orient(result, player.getEyeLocation(), entity);
        return result;
    }

    private static void orient(Location location, Location target,
                               SceneDefinition.SceneEntityDefinition entity) {
        if (!entity.facePlayer()) return;
        Vector direction = target.toVector().subtract(location.toVector());
        if (direction.lengthSquared() == 0) return;
        location.setDirection(direction);
    }

    private static String arg(Map<String, String> args, String key) {
        for (Map.Entry<String, String> entry : args.entrySet()) if (entry.getKey().equalsIgnoreCase(key)) return entry.getValue();
        return null;
    }

    private static long longArg(Map<String, String> args, String key, long fallback) {
        try { return Long.parseLong(arg(args, key)); } catch (RuntimeException exception) { return fallback; }
    }

    private static double doubleArg(Map<String, String> args, String key, double fallback) {
        try { return Double.parseDouble(arg(args, key)); } catch (RuntimeException exception) { return fallback; }
    }

    private static boolean boolArg(Map<String, String> args, String key, boolean fallback) {
        String value = arg(args, key);
        return value == null ? fallback : Boolean.parseBoolean(value);
    }
}
