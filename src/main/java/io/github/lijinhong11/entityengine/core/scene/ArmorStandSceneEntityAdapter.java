package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.util.Vector3f;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

final class ArmorStandSceneEntityAdapter extends GenericSceneEntityAdapter {
    private static final Map<String, Integer> POSES = Map.of("head", 16, "body", 17, "left-arm", 18,
            "right-arm", 19, "left-leg", 20, "right-leg", 21);

    ArmorStandSceneEntityAdapter(Logger logger) { super(logger); }

    @Override public boolean supports(EntityType type) { return type == EntityType.ARMOR_STAND; }

    @Override
    public List<EntityData<?>> metadata(SceneDefinition.SceneEntityDefinition entity, Player viewer) {
        List<EntityData<?>> result = new ArrayList<>();
        ScenePropertyReader p = properties(entity);
        int flags = (p.bool("Small", false) ? 1 : 0) | (p.bool("Arms", false) ? 4 : 0)
                | (p.bool("NoBasePlate", false) ? 8 : 0) | (p.bool("Marker", false) ? 16 : 0);
        if (flags != 0) result.add(new EntityData<>(15, EntityDataTypes.BYTE, (byte) flags));
        Object rawPose = p.raw("Pose");
        if (rawPose instanceof Map<?, ?> poses) {
            poses.forEach((part, value) -> {
                Integer index = POSES.get(String.valueOf(part).toLowerCase(Locale.ROOT));
                org.bukkit.util.Vector rotation = value instanceof Map<?, ?> map ? rawVector(map) : null;
                if (index == null || rotation == null) p.warn("Pose." + part, "pose X/Y/Z mapping");
                else result.add(new EntityData<>(index, EntityDataTypes.ROTATION, new Vector3f(
                        (float) rotation.getX(), (float) rotation.getY(), (float) rotation.getZ())));
            });
        }
        appendBase(entity, result);
        return result;
    }

    private static org.bukkit.util.Vector rawVector(Map<?, ?> map) {
        double[] xyz = new double[3];
        String[] names = {"x", "y", "z"};
        for (int i = 0; i < names.length; i++) {
            Object found = null;
            for (Map.Entry<?, ?> entry : map.entrySet()) if (String.valueOf(entry.getKey()).equalsIgnoreCase(names[i])) found = entry.getValue();
            if (!(found instanceof Number number) || !Double.isFinite(number.doubleValue())) return null;
            xyz[i] = number.doubleValue();
        }
        return new org.bukkit.util.Vector(xyz[0], xyz[1], xyz[2]);
    }
}
