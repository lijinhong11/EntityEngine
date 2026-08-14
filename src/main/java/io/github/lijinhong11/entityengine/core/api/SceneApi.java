package io.github.lijinhong11.entityengine.core.api;

import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.Set;
import java.util.Map;
import java.util.UUID;

public interface SceneApi {
    Set<String> ids();
    Optional<SceneDefinition> definition(String id);
    boolean show(String id, Player player);
    boolean hide(String id, Player player);
    boolean isVisible(String id, Player player);
    boolean showOwned(String sceneId, Player player, UUID owner, Map<String, Object> variables, boolean replace);
    boolean isOwned(Player player, UUID owner);
    boolean setTextOwned(Player player, UUID owner, String stableId, String text);
    boolean closeOwned(Player player, UUID owner);
    Optional<Map<String, Object>> variables(Player player);
}
