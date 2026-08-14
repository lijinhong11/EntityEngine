package io.github.lijinhong11.entityengine.core.spawner;

import io.github.lijinhong11.entityengine.core.model.SpawnerDefinition;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Mutable operational state for one installed spawner definition. */
public final class SpawnerInstance {
    private SpawnerDefinition definition;
    private boolean enabled;
    private final Set<UUID> activeMobIds = new LinkedHashSet<>();
    private long nextAttemptTick;
    private long warmupUntilTick;

    public SpawnerInstance(SpawnerDefinition definition, boolean enabled, long nextAttemptTick,
                           long warmupUntilTick) {
        this.definition = Objects.requireNonNull(definition, "definition");
        this.enabled = enabled;
        this.nextAttemptTick = Math.max(0, nextAttemptTick);
        this.warmupUntilTick = Math.max(0, warmupUntilTick);
    }

    public SpawnerDefinition definition() { return definition; }
    public boolean enabled() { return enabled; }
    public Set<UUID> activeMobIds() { return Set.copyOf(activeMobIds); }
    public long nextAttemptTick() { return nextAttemptTick; }
    public long warmupUntilTick() { return warmupUntilTick; }
    public boolean warmingUp(long tick) { return warmupUntilTick > tick; }

    void definition(SpawnerDefinition definition) { this.definition = Objects.requireNonNull(definition, "definition"); }
    void enabled(boolean enabled) { this.enabled = enabled; }
    Set<UUID> mutableActiveMobIds() { return activeMobIds; }
    void nextAttemptTick(long tick) { nextAttemptTick = Math.max(0, tick); }
    void warmupUntilTick(long tick) { warmupUntilTick = Math.max(0, tick); }
}
