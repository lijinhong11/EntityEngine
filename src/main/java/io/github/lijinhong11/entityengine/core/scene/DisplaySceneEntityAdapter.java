package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import com.github.retrooper.packetevents.util.Vector3f;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import io.github.lijinhong11.entityengine.core.util.MinecraftColor;
import io.github.lijinhong11.mittellib.utils.components.ComponentUtils;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

final class DisplaySceneEntityAdapter extends GenericSceneEntityAdapter {
    private static final Map<String, Byte> ITEM_MODES = Map.ofEntries(
            Map.entry("NONE", (byte) 0), Map.entry("THIRD_PERSON_LEFTHAND", (byte) 1),
            Map.entry("THIRD_PERSON_RIGHTHAND", (byte) 2), Map.entry("FIRST_PERSON_LEFTHAND", (byte) 3),
            Map.entry("FIRST_PERSON_RIGHTHAND", (byte) 4), Map.entry("HEAD", (byte) 5),
            Map.entry("GUI", (byte) 6), Map.entry("GROUND", (byte) 7), Map.entry("FIXED", (byte) 8));
    private static final Map<String, Byte> BILLBOARDS = Map.of(
            "FIXED", (byte) 0, "VERTICAL", (byte) 1, "HORIZONTAL", (byte) 2, "CENTER", (byte) 3);

    DisplaySceneEntityAdapter(Logger logger) {
        super(logger);
    }

    @Override
    public boolean supports(EntityType type) {
        return type == EntityType.ITEM_DISPLAY || type == EntityType.TEXT_DISPLAY || type == EntityType.BLOCK_DISPLAY;
    }

    @Override
    public List<EntityData<?>> metadata(SceneDefinition.SceneEntityDefinition entity, Player viewer) {
        List<EntityData<?>> result = new ArrayList<>();
        ScenePropertyReader p = properties(entity);
        Vector translation = p.vector("Translation");
        Vector scale = p.vector("Scale");
        if (translation != null) result.add(new EntityData<>(11, EntityDataTypes.VECTOR3F, vector(translation)));
        if (scale != null) result.add(new EntityData<>(12, EntityDataTypes.VECTOR3F, vector(scale)));
        String billboard = p.string("Billboard");
        if (billboard != null) addEnum(result, 15, EntityDataTypes.BYTE, BILLBOARDS, billboard, p, "Billboard");
        int[] brightness = p.brightness();
        if (brightness != null) result.add(new EntityData<>(16, EntityDataTypes.INT,
                (brightness[0] << 4) | (brightness[1] << 20)));
        addPositiveFloat(result, 17, p.number("ViewRange", 0));
        addPositiveFloat(result, 18, p.number("ShadowRadius", 0));
        double shadow = p.number("ShadowStrength", 1);
        if (shadow != 1) result.add(new EntityData<>(19, EntityDataTypes.FLOAT, (float) shadow));
        if (p.raw("GlowColor") != null) result.add(new EntityData<>(22, EntityDataTypes.INT, p.integer("GlowColor", -1)));

        if (entity.type() == EntityType.ITEM_DISPLAY) {
            p.item("Item").ifPresent(item -> result.add(new EntityData<>(23, EntityDataTypes.ITEMSTACK,
                    SpigotConversionUtil.fromBukkitItemStack(item))));
            String mode = p.string("ItemDisplay");
            if (mode != null) addEnum(result, 24, EntityDataTypes.BYTE, ITEM_MODES, mode, p, "ItemDisplay");
        } else if (entity.type() == EntityType.TEXT_DISPLAY) {
            String text = p.string("Text");
            if (text != null) result.add(new EntityData<>(23, EntityDataTypes.ADV_COMPONENT, ComponentUtils.deserialize(text)));
            int width = p.integer("LineWidth", -1);
            if (width > 0) result.add(new EntityData<>(24, EntityDataTypes.INT, width));
            Object background = p.raw("Background");
            if (background != null) {
                try {
                    result.add(new EntityData<>(25, EntityDataTypes.INT, MinecraftColor.parse(background)));
                } catch (IllegalArgumentException exception) {
                    p.warn("Background", exception.getMessage());
                }
            }
            if (p.raw("TextOpacity") != null) result.add(new EntityData<>(26, EntityDataTypes.BYTE, (byte) p.integer("TextOpacity", -1)));
            byte flags = textFlags(p);
            if (flags != 0) result.add(new EntityData<>(27, EntityDataTypes.BYTE, flags));
        } else {
            p.block("Block").ifPresent(block -> result.add(new EntityData<>(23, EntityDataTypes.BLOCK_STATE,
                    SpigotConversionUtil.fromBukkitBlockData(block).getGlobalId())));
        }
        appendBase(entity, result);
        return result;
    }

    private static Vector3f vector(Vector value) {
        return new Vector3f((float) value.getX(), (float) value.getY(), (float) value.getZ());
    }

    private static void addPositiveFloat(List<EntityData<?>> result, int index, double value) {
        if (value > 0) result.add(new EntityData<>(index, EntityDataTypes.FLOAT, (float) value));
    }

    private static <T> void addEnum(List<EntityData<?>> result, int index,
                                    com.github.retrooper.packetevents.protocol.entity.data.EntityDataType<T> type,
                                    Map<String, T> values, String raw, ScenePropertyReader properties, String key) {
        T value = values.get(raw.toUpperCase(Locale.ROOT));
        if (value == null) properties.warn(key, "known enum value");
        else result.add(new EntityData<>(index, type, value));
    }

    private static byte textFlags(ScenePropertyReader p) {
        int flags = (p.bool("TextShadow", false) ? 1 : 0) | (p.bool("SeeThrough", false) ? 2 : 0)
                | (p.bool("DefaultBackground", false) ? 4 : 0);
        String alignment = p.string("Alignment");
        if (alignment != null) {
            if (alignment.equalsIgnoreCase("LEFT")) flags |= 8;
            else if (alignment.equalsIgnoreCase("RIGHT")) flags |= 16;
            else if (!alignment.equalsIgnoreCase("CENTER")) p.warn("Alignment", "LEFT, CENTER, or RIGHT");
        }
        return (byte) flags;
    }
}
