package io.github.lijinhong11.entityengine.core.scene;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.entity.data.EntityData;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDestroyEntities;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityHeadLook;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityMetadata;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSpawnEntity;
import com.github.retrooper.packetevents.wrapper.PacketWrapper;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class PacketEntityRenderer {
    private static final Vector3d ZERO_VELOCITY = new Vector3d(0, 0, 0);
    private final SceneAdapterRegistry adapters;
    private final Set<Integer> allocated = new HashSet<>();
    private final Map<UUID, Map<String, SceneSession.EntityHandle>> stableHandles = new HashMap<>();
    private final Map<UUID, Map<Integer, SceneSession.EntityHandle>> networkHandles = new HashMap<>();
    private int nextId = Integer.MAX_VALUE;

    public PacketEntityRenderer(SceneAdapterRegistry adapters) {
        this.adapters = adapters;
    }

    public SceneSession.EntityHandle spawn(Player viewer, SceneDefinition.SceneEntityDefinition entity, Location location) {
        int networkId = allocate();
        SceneEntityAdapter adapter = adapters.adapter(entity.type());
        SceneSession.EntityHandle handle = new SceneSession.EntityHandle(entity, networkId, location.clone());
        UUID viewerId = viewer.getUniqueId();
        String stableId = entity.id().toLowerCase(Locale.ROOT);
        Map<String, SceneSession.EntityHandle> stable = stableHandles.computeIfAbsent(viewerId, ignored -> new HashMap<>());
        Map<Integer, SceneSession.EntityHandle> network = networkHandles.computeIfAbsent(viewerId, ignored -> new HashMap<>());
        try {
            if (stable.putIfAbsent(stableId, handle) != null || network.putIfAbsent(networkId, handle) != null) {
                throw new IllegalStateException("Duplicate packet handle for viewer: " + entity.id());
            }
            float renderedYaw = adapter.renderYaw(location.getYaw());
            send(viewer, new WrapperPlayServerSpawnEntity(networkId, UUID.randomUUID(),
                    SpigotConversionUtil.fromBukkitEntityType(entity.type()), packetLocation(location, renderedYaw), renderedYaw,
                    adapter.spawnData(entity, viewer, location), ZERO_VELOCITY));
            List<EntityData<?>> metadata = adapter.metadata(entity, viewer);
            if (!metadata.isEmpty()) metadata(viewer, networkId, metadata);
            rotation(viewer, handle, location.getYaw(), location.getPitch());
            return handle;
        } catch (RuntimeException exception) {
            stable.remove(stableId, handle);
            network.remove(networkId, handle);
            if (stable.isEmpty()) stableHandles.remove(viewerId);
            if (network.isEmpty()) networkHandles.remove(viewerId);
            try {
                send(viewer, new WrapperPlayServerDestroyEntities(networkId));
            } catch (RuntimeException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            release(networkId);
            throw exception;
        }
    }

    public void destroy(Player viewer, java.util.Collection<SceneSession.EntityHandle> handles) {
        if (handles.isEmpty()) return;
        int[] ids = handles.stream().mapToInt(SceneSession.EntityHandle::networkId).toArray();
        send(viewer, new WrapperPlayServerDestroyEntities(ids));
        UUID viewerId = viewer.getUniqueId();
        Map<String, SceneSession.EntityHandle> stable = stableHandles.get(viewerId);
        Map<Integer, SceneSession.EntityHandle> network = networkHandles.get(viewerId);
        for (SceneSession.EntityHandle handle : handles) {
            release(handle.networkId());
            if (stable != null) stable.remove(handle.definition().id().toLowerCase(Locale.ROOT));
            if (network != null) network.remove(handle.networkId());
        }
        if (stable != null && stable.isEmpty()) stableHandles.remove(viewerId);
        if (network != null && network.isEmpty()) networkHandles.remove(viewerId);
    }

    public SceneSession.EntityHandle handle(Player viewer, String stableId) {
        Map<String, SceneSession.EntityHandle> handles = stableHandles.get(viewer.getUniqueId());
        return handles == null || stableId == null ? null : handles.get(stableId.toLowerCase(Locale.ROOT));
    }

    public SceneSession.EntityHandle handle(Player viewer, int networkId) {
        Map<Integer, SceneSession.EntityHandle> handles = networkHandles.get(viewer.getUniqueId());
        return handles == null ? null : handles.get(networkId);
    }

    public void teleport(Player viewer, SceneSession.EntityHandle handle, Location location) {
        SceneEntityAdapter adapter = adapters.adapter(handle.definition().type());
        send(viewer, new WrapperPlayServerEntityTeleport(handle.networkId(),
                packetLocation(location, adapter.renderYaw(location.getYaw())), true));
        handle.location(location);
    }

    public void headLook(Player viewer, SceneSession.EntityHandle handle, float yaw) {
        SceneEntityAdapter adapter = adapters.adapter(handle.definition().type());
        send(viewer, new WrapperPlayServerEntityHeadLook(handle.networkId(), adapter.renderYaw(yaw)));
    }

    public void rotation(Player viewer, SceneSession.EntityHandle handle, float yaw, float pitch) {
        SceneEntityAdapter adapter = adapters.adapter(handle.definition().type());
        send(viewer, new WrapperPlayServerEntityRotation(handle.networkId(), adapter.renderYaw(yaw), pitch, true));
        headLook(viewer, handle, yaw);
    }

    public void metadata(Player viewer, int networkId, List<EntityData<?>> metadata) {
        send(viewer, new WrapperPlayServerEntityMetadata(networkId, metadata));
    }

    private int allocate() {
        if (allocated.size() == Integer.MAX_VALUE) throw new IllegalStateException("No positive packet entity IDs available");
        int start = nextId;
        do {
            int candidate = nextId;
            nextId = nextId == 1 ? Integer.MAX_VALUE : nextId - 1;
            if (candidate > 0 && allocated.add(candidate)) return candidate;
        } while (nextId != start);
        throw new IllegalStateException("No positive packet entity IDs available");
    }

    private void release(int id) { allocated.remove(id); }

    private static com.github.retrooper.packetevents.protocol.world.Location packetLocation(Location location, float yaw) {
        return new com.github.retrooper.packetevents.protocol.world.Location(location.getX(), location.getY(), location.getZ(),
                yaw, location.getPitch());
    }

    private static void send(Player player, PacketWrapper<?> packet) {
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }
}
