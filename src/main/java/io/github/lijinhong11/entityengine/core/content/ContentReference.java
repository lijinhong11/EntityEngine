package io.github.lijinhong11.entityengine.core.content;

import io.github.lijinhong11.entityengine.core.skill.SkillReference;

/** Shared parser for the three local-first content namespaces. */
public final class ContentReference {
    private ContentReference() { }

    public static SkillReference parse(String raw) { return SkillReference.parse(raw); }
}
