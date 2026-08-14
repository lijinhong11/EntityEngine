package io.github.lijinhong11.entityengine.core.skill;

import java.util.Optional;
import java.util.UUID;

/** Observable and cancellable skill execution. */
public interface SkillExecutionHandle {
    enum Status { SCHEDULED, RUNNING, COMPLETED, CANCELLED }

    UUID id();
    Status status();
    Optional<SkillResult> result();
    boolean cancel();
}
