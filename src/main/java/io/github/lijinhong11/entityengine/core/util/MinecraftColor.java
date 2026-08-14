package io.github.lijinhong11.entityengine.core.util;

import java.util.Locale;
import java.util.Map;

/** Parses TextDisplay colors into ARGB metadata values. */
public final class MinecraftColor {
    private static final Map<String, Integer> COLORS = Map.ofEntries(
            Map.entry("0", 0x000000), Map.entry("black", 0x000000),
            Map.entry("1", 0x0000AA), Map.entry("dark_blue", 0x0000AA),
            Map.entry("2", 0x00AA00), Map.entry("dark_green", 0x00AA00),
            Map.entry("3", 0x00AAAA), Map.entry("dark_aqua", 0x00AAAA),
            Map.entry("4", 0xAA0000), Map.entry("dark_red", 0xAA0000),
            Map.entry("5", 0xAA00AA), Map.entry("dark_purple", 0xAA00AA),
            Map.entry("6", 0xFFAA00), Map.entry("gold", 0xFFAA00),
            Map.entry("7", 0xAAAAAA), Map.entry("gray", 0xAAAAAA), Map.entry("grey", 0xAAAAAA),
            Map.entry("8", 0x555555), Map.entry("dark_gray", 0x555555), Map.entry("dark_grey", 0x555555),
            Map.entry("9", 0x5555FF), Map.entry("blue", 0x5555FF),
            Map.entry("a", 0x55FF55), Map.entry("green", 0x55FF55),
            Map.entry("b", 0x55FFFF), Map.entry("aqua", 0x55FFFF),
            Map.entry("c", 0xFF5555), Map.entry("red", 0xFF5555),
            Map.entry("d", 0xFF55FF), Map.entry("light_purple", 0xFF55FF),
            Map.entry("e", 0xFFFF55), Map.entry("yellow", 0xFFFF55),
            Map.entry("f", 0xFFFFFF), Map.entry("white", 0xFFFFFF));

    private MinecraftColor() {
    }

    public static int parse(Object value) {
        if (value instanceof Number number && Double.isFinite(number.doubleValue())) {
            return number.intValue();
        }
        if (!(value instanceof String text)) {
            throw new IllegalArgumentException("Expected an ARGB integer or color string");
        }
        String normalized = text.trim().toLowerCase(Locale.ROOT);
        if (normalized.equals("transparent")) {
            return 0x00000000;
        }
        if (normalized.matches("#[0-9a-f]{6}")) {
            return 0xFF000000 | Integer.parseInt(normalized.substring(1), 16);
        }
        if (normalized.startsWith("&")) {
            String name = normalized.substring(1).replace('-', '_').replace(' ', '_');
            Integer rgb = COLORS.get(name);
            if (rgb != null) {
                return 0xFF000000 | rgb;
            }
        }
        throw new IllegalArgumentException(
                "Expected transparent, #RRGGBB, &0-&f, or a Minecraft color such as &red");
    }
}
