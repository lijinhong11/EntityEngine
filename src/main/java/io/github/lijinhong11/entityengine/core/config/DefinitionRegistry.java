package io.github.lijinhong11.entityengine.core.config;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

public final class DefinitionRegistry {
    private final AtomicReference<ConfigSnapshot> current = new AtomicReference<>(ConfigSnapshot.empty());

    public void install(ConfigSnapshot snapshot) {
        current.set(Objects.requireNonNull(snapshot, "snapshot"));
    }

    public ConfigSnapshot snapshot() {
        return current.get();
    }
}
