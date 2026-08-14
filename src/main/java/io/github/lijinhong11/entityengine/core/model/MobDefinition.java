package io.github.lijinhong11.entityengine.core.model;

import org.bukkit.entity.EntityType;

import java.util.List;
import java.util.Objects;

public record MobDefinition(
        String id, EntityType type, String display, double health, double damage,
        Options options, EquipmentDefinition equipment, BossBarDefinition bossBar,
        List<String> drops, List<TriggeredSkill> skills
) {
    public MobDefinition {
        id = SkillDefinition.required(id, "id");
        Objects.requireNonNull(type, "type");
        display = Objects.requireNonNull(display, "display");
        if (!Double.isFinite(health) || health <= 0) throw new IllegalArgumentException("Health must be finite and positive");
        if (!Double.isFinite(damage) || damage < 0) throw new IllegalArgumentException("Damage must be finite and nonnegative");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(equipment, "equipment");
        Objects.requireNonNull(bossBar, "bossBar");
        drops = List.copyOf(Objects.requireNonNull(drops, "drops"));
        skills = List.copyOf(Objects.requireNonNull(skills, "skills"));
    }

    public record Options(
            boolean ai, boolean invulnerable, boolean silent,
            boolean preventOtherDrops, boolean alwaysShowName
    ) { }
}
