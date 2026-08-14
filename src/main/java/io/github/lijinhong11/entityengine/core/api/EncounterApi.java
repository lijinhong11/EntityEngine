package io.github.lijinhong11.entityengine.core.api;

import io.github.lijinhong11.entityengine.core.model.EncounterDefinition;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Main-thread API for ephemeral encounter sessions owned by managed local mobs. */
public interface EncounterApi {
    Set<String> ids();
    Optional<EncounterDefinition> definition(String id);
    Collection<EncounterView> active();

    /** Starts an encounter, returning the existing instance when this mob already owns one. */
    Optional<UUID> start(String encounterId, UUID mobEntityId);
    boolean stop(UUID instanceId);
    boolean signal(UUID instanceId, String name);
    Optional<EncounterView> byMob(UUID mobEntityId);

    record EncounterView(UUID instanceId, String definitionId, UUID mobEntityId,
                         String phaseId, int phaseIndex, int participants) { }
}
