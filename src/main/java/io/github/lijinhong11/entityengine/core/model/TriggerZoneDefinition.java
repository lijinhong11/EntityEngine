package io.github.lijinhong11.entityengine.core.model;

import io.github.lijinhong11.entityengine.core.api.TriggerZoneApi;

import java.util.Objects;

public record TriggerZoneDefinition(String id, TriggerZoneApi.ZoneSpec spec) {
    public TriggerZoneDefinition {
        id = SkillDefinition.required(id, "id");
        spec = Objects.requireNonNull(spec, "spec");
        if (spec instanceof TriggerZoneApi.LogicalPoint) {
            throw new IllegalArgumentException("Configured trigger zones must be physical");
        }
    }
}
