package io.github.lijinhong11.entityengine.core.scene;

import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class SceneSession {
    private final Player player;
    private final SceneDefinition definition;
    private final Location spawnLocation;
    private final Map<String, EntityHandle> byStableId = new LinkedHashMap<>();
    private final Map<Integer, EntityHandle> byNetworkId = new HashMap<>();
    private final UUID owner;
    private final Map<String, Object> initialVariables;
    private final Map<String, Object> variables;
    private final Map<String, BehaviorState> behaviorStates = new HashMap<>();
    private long generation = 1;
    private boolean open = true;
    private boolean movementLockOwned;

    SceneSession(Player player, SceneDefinition definition, UUID owner, Map<String, Object> variables) {
        this.player = player;
        this.definition = definition;
        this.owner = owner;
        this.initialVariables = Map.copyOf(variables);
        this.variables = new HashMap<>(initialVariables);
        this.spawnLocation = player.getLocation().clone();
    }

    public Player player() { return player; }
    public SceneDefinition definition() { return definition; }
    public Location spawnLocation() { return spawnLocation.clone(); }
    public Map<String, EntityHandle> handles() { return java.util.Collections.unmodifiableMap(byStableId); }
    public EntityHandle handle(String stableId) { return stableId == null ? null : byStableId.get(stableId.toLowerCase(Locale.ROOT)); }
    public EntityHandle handle(int networkId) { return byNetworkId.get(networkId); }
    public UUID owner() { return owner; }
    public Map<String, Object> initialVariables() { return initialVariables; }
    public Map<String, Object> variables() { return variables; }
    Map<String, BehaviorState> behaviorStates() { return behaviorStates; }
    public long generation() { return generation; }
    public boolean valid(long expectedGeneration) { return open && generation == expectedGeneration; }
    public boolean open() { return open; }
    public boolean movementLockOwned() { return movementLockOwned; }
    void movementLockOwned(boolean value) { movementLockOwned = value; }

    void add(EntityHandle handle) {
        String key = handle.definition().id().toLowerCase(Locale.ROOT);
        if (byStableId.putIfAbsent(key, handle) != null || byNetworkId.putIfAbsent(handle.networkId(), handle) != null) {
            throw new IllegalStateException("Duplicate scene entity handle: " + handle.definition().id());
        }
    }

    void close() {
        open = false;
        generation++;
        variables.clear();
        behaviorStates.clear();
    }

    public static final class EntityHandle {
        private final SceneDefinition.SceneEntityDefinition definition;
        private final int networkId;
        private Location location;

        EntityHandle(SceneDefinition.SceneEntityDefinition definition, int networkId, Location location) {
            this.definition = definition;
            this.networkId = networkId;
            this.location = location;
        }

        public SceneDefinition.SceneEntityDefinition definition() { return definition; }
        public int networkId() { return networkId; }
        public Location location() { return location.clone(); }
        void location(Location value) { location = value.clone(); }
    }

    static final class BehaviorState {
        long lastFire;
        boolean inside;
        boolean running;

        BehaviorState(long tick) { lastFire = tick; }
    }
}
