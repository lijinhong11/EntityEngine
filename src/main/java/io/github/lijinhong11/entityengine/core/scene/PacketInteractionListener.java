package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.event.PacketListener;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import org.bukkit.entity.Player;

final class PacketInteractionListener implements PacketListener {
    private final SceneService service;

    PacketInteractionListener(SceneService service) {
        this.service = service;
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.INTERACT_ENTITY) return;
        Player player = event.getPlayer();
        if (player == null) return;
        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
        if (!service.hasEntity(player, packet.getEntityId())) return;
        event.setCancelled(true);
        SceneDefinition.ClickType click = packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK
                ? SceneDefinition.ClickType.LEFT : SceneDefinition.ClickType.RIGHT;
        service.dispatch(() -> service.interact(player, packet.getEntityId(), click));
    }
}
