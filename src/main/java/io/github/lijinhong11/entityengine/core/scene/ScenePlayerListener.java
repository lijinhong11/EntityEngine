package io.github.lijinhong11.entityengine.core.scene;

import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

final class ScenePlayerListener implements Listener {
    private final SceneService service;

    ScenePlayerListener(SceneService service) { this.service = service; }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void move(PlayerMoveEvent event) {
        if (!service.isMovementLocked(event.getPlayer())) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) return;
        event.setTo(new Location(from.getWorld(), from.getX(), from.getY(), from.getZ(), to.getYaw(), to.getPitch()));
    }

    @EventHandler public void quit(PlayerQuitEvent event) { service.close(event.getPlayer()); }
    @EventHandler public void world(PlayerChangedWorldEvent event) { service.close(event.getPlayer()); }
    @EventHandler public void respawn(PlayerRespawnEvent event) { service.close(event.getPlayer()); }
}
