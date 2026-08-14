package io.github.lijinhong11.entityengine.core.scene;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.github.retrooper.packetevents.protocol.component.builtin.item.ItemProfile;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import com.github.retrooper.packetevents.protocol.entity.data.EntityDataTypes;
import com.github.retrooper.packetevents.protocol.entity.pose.EntityPose;
import com.github.retrooper.packetevents.protocol.player.HumanoidArm;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import io.github.lijinhong11.mittellib.utils.components.ComponentUtils;
import org.bukkit.Bukkit;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

final class MannequinSceneEntityAdapter extends GenericSceneEntityAdapter {
    private static final Map<String, Byte> LAYERS = Map.of("cape", (byte) 1, "jacket", (byte) 2,
            "left_sleeve", (byte) 4, "right_sleeve", (byte) 8, "left_pants_leg", (byte) 16,
            "right_pants_leg", (byte) 32, "hat", (byte) 64);

    MannequinSceneEntityAdapter(Logger logger) { super(logger); }

    @Override public boolean supports(EntityType type) { return type == EntityType.MANNEQUIN; }

    @Override
    public float renderYaw(float logicalYaw) {
        return logicalYaw + 180.0F;
    }

    @Override
    public List<EntityData<?>> metadata(SceneDefinition.SceneEntityDefinition entity, Player viewer) {
        List<EntityData<?>> result = new ArrayList<>();
        ScenePropertyReader p = properties(entity);
        String posture = p.string("Posture");
        if (posture != null) try {
            result.add(new EntityData<>(6, EntityDataTypes.ENTITY_POSE, EntityPose.valueOf(posture.toUpperCase(Locale.ROOT))));
        } catch (IllegalArgumentException exception) { p.warn("Posture", "entity pose"); }
        String hand = p.string("MainHand");
        if (hand != null) try {
            result.add(new EntityData<>(15, EntityDataTypes.HUMANOID_ARM, HumanoidArm.valueOf(hand.toUpperCase(Locale.ROOT))));
        } catch (IllegalArgumentException exception) { p.warn("MainHand", "humanoid arm"); }
        List<String> hidden = p.strings("HiddenLayers");
        if (!hidden.isEmpty()) {
            byte mask = 0x7f;
            for (String layer : hidden) {
                Byte bit = LAYERS.get(layer.toLowerCase(Locale.ROOT));
                if (bit == null) p.warn("HiddenLayers", "known skin layers");
                else mask &= (byte) ~bit;
            }
            result.add(new EntityData<>(16, EntityDataTypes.BYTE, mask));
        }
        String profileName = p.string("Profile");
        if (profileName != null) {
            PlayerProfile profile = profileName.equalsIgnoreCase("%player%") ? viewer.getPlayerProfile()
                    : Bukkit.getOfflinePlayer(profileName).getPlayerProfile();
            result.add(new EntityData<>(17, EntityDataTypes.RESOLVABLE_PROFILE, profile(profile)));
        }
        if (p.bool("Immovable", false)) result.add(new EntityData<>(18, EntityDataTypes.BOOLEAN, true));
        String description = p.string("Description");
        if (description != null) result.add(new EntityData<>(19, EntityDataTypes.OPTIONAL_ADV_COMPONENT,
                Optional.of(ComponentUtils.deserialize(description))));
        appendBase(entity, result);
        return result;
    }

    private static ItemProfile profile(PlayerProfile profile) {
        List<ItemProfile.Property> properties = new ArrayList<>();
        for (ProfileProperty property : profile.getProperties()) properties.add(new ItemProfile.Property(
                property.getName(), property.getValue(), property.getSignature()));
        return new ItemProfile(profile.getName(), profile.getId(), properties);
    }
}
