package io.github.lijinhong11.entityengine.core.encounter;

import io.github.lijinhong11.entityengine.core.model.EncounterDefinition;
import io.github.lijinhong11.entityengine.core.mob.MobInstance;
import io.github.lijinhong11.entityengine.core.skill.SkillExecutionHandle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class EncounterSession {
    final UUID id;
    final EncounterDefinition definition;
    final MobInstance mob;
    final Map<UUID, Participant> participants = new HashMap<>();
    final Set<String> signals = new HashSet<>();
    final List<SkillExecutionHandle> entryHandles = new ArrayList<>();
    int phaseIndex;
    long phaseEnteredTick;

    EncounterSession(UUID id, EncounterDefinition definition, MobInstance mob, long tick) {
        this.id = id;
        this.definition = definition;
        this.mob = mob;
        phaseEnteredTick = tick;
    }

    EncounterDefinition.Phase phase() { return definition.phases().get(phaseIndex); }

    static final class Participant {
        boolean replaceAttempted;
    }
}
