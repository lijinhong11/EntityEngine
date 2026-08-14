package io.github.lijinhong11.entityengine.core.integration.mythic.components;

import io.github.lijinhong11.entityengine.core.skill.TargetSelection;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.api.skills.targeters.IEntityTargeter;
import io.lumine.mythic.bukkit.BukkitAdapter;
import io.lumine.mythic.bukkit.events.MythicTargeterLoadEvent;

import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;

/** Mythic dispatches dual-interface targeters as entity targeters, so location results are rejected explicitly. */
public final class EntityEngineTargeter implements IEntityTargeter {
    private final EntityEngineComponents.Call call;
    private final Map<SkillMetadata, TargetSelection> selections = new WeakHashMap<>();

    public EntityEngineTargeter(MythicTargeterLoadEvent event) { call = EntityEngineComponents.call(event.getConfig()); }

    @Override public Collection<AbstractEntity> getEntities(SkillMetadata metadata) {
        TargetSelection selected = selection(metadata);
        if (!selected.locations().isEmpty()) {
            throw new IllegalArgumentException("@ee:targeter component returned location targets; reverse targeters support entity targets only");
        }
        return selected.entities().stream().map(BukkitAdapter::adapt).toList();
    }

    private synchronized TargetSelection selection(SkillMetadata metadata) {
        return selections.computeIfAbsent(metadata, key -> EntityEngineComponents.select(call, key));
    }
}
