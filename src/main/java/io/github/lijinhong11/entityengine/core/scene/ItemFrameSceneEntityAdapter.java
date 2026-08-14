package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.world.Direction;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

final class ItemFrameSceneEntityAdapter extends GenericSceneEntityAdapter {
    ItemFrameSceneEntityAdapter(Logger logger) { super(logger); }

    @Override public boolean supports(EntityType type) {
        return type == EntityType.ITEM_FRAME || type == EntityType.GLOW_ITEM_FRAME;
    }

    @Override
    public List<EntityData<?>> metadata(SceneDefinition.SceneEntityDefinition entity, Player viewer) {
        List<EntityData<?>> result = new ArrayList<>();
        ScenePropertyReader p = properties(entity);
        p.item("Item").ifPresent(item -> result.add(new EntityData<>(9, EntityDataTypes.ITEMSTACK,
                SpigotConversionUtil.fromBukkitItemStack(item))));
        int rotation = p.integer("FrameRotation", 0);
        if (rotation != 0) result.add(new EntityData<>(10, EntityDataTypes.INT, Math.floorMod(rotation, 8)));
        appendBase(entity, result);
        return result;
    }

    @Override
    public int spawnData(SceneDefinition.SceneEntityDefinition entity, Player viewer, Location location) {
        if (entity.facePlayer()) {
            double dx = viewer.getX() - location.getX();
            double dz = viewer.getZ() - location.getZ();
            if (Math.abs(dx) > Math.abs(dz)) return dx > 0 ? 5 : 4;
            return dz > 0 ? 3 : 2;
        }
        String facing = properties(entity).string("Facing");
        if (facing == null) return Direction.SOUTH.ordinal();
        try { return Direction.valueOf(facing.toUpperCase(Locale.ROOT)).ordinal(); }
        catch (IllegalArgumentException exception) {
            properties(entity).warn("Facing", "direction");
            return Direction.SOUTH.ordinal();
        }
    }
}
