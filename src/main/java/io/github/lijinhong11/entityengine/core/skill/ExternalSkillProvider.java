package io.github.lijinhong11.entityengine.core.skill;

import java.util.Set;

/** Optional skill engine boundary. Implementations must not assume Mythic classes are present in core. */
public interface ExternalSkillProvider {
    ExternalSkillProvider NONE = new ExternalSkillProvider() {
        @Override public boolean exists(String id) { return false; }
        @Override public boolean cast(SkillInvocation invocation) { return false; }
    };

    boolean exists(String id);
    boolean cast(SkillInvocation invocation);
    default Set<String> ids() { return Set.of(); }
}
