package io.github.lijinhong11.entityengine.core.model;

import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;

import java.util.Objects;

public record BossBarDefinition(
        boolean enabled, String title, BarColor color, BarStyle style, double range
) {
    public BossBarDefinition {
        title = Objects.requireNonNull(title, "title");
        Objects.requireNonNull(color, "color");
        Objects.requireNonNull(style, "style");
        if (!Double.isFinite(range) || range < 0) throw new IllegalArgumentException("Boss bar range must be finite and nonnegative");
    }
}
