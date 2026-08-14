package io.github.lijinhong11.entityengine.core.spawner;

import java.io.IOException;
import java.util.Map;

/** Stores operational state only; spawner definitions remain owned by the config loader. */
public interface SpawnerStateStore {
    Map<String, StoredState> load() throws IOException;
    void save(Map<String, StoredState> states) throws IOException;

    record StoredState(boolean enabled, long nextAttemptEpochMillis, long warmupUntilEpochMillis) {
        public StoredState {
            nextAttemptEpochMillis = Math.max(0, nextAttemptEpochMillis);
            warmupUntilEpochMillis = Math.max(0, warmupUntilEpochMillis);
        }
    }
}
