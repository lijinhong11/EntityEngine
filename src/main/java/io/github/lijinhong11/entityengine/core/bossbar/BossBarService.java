package io.github.lijinhong11.entityengine.core.bossbar;

import io.github.lijinhong11.entityengine.core.mob.MobInstance;
import io.github.lijinhong11.entityengine.core.model.BossBarDefinition;
import io.github.lijinhong11.mittellib.utils.components.ComponentUtils;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class BossBarService {
    private final JavaPlugin plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private BukkitTask task;

    public BossBarService(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    public void open(MobInstance mob) {
        requireMainThread();
        BossBarDefinition definition = mob.definition().bossBar();
        if (!definition.enabled()) return;
        close(mob);
        BossBar bar = Bukkit.createBossBar(title(mob), definition.color(), definition.style());
        sessions.put(mob.instanceId(), new Session(mob, bar));
        update(sessions.get(mob.instanceId()));
        if (task == null) task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 1, 10);
    }

    public void close(MobInstance mob) {
        requireMainThread();
        Session removed = sessions.remove(mob.instanceId());
        if (removed != null) removed.bar.removeAll();
        stopIfEmpty();
    }

    public void clear() {
        requireMainThread();
        sessions.values().forEach(session -> session.bar.removeAll());
        sessions.clear();
        if (task != null) task.cancel();
        task = null;
    }

    public void shutdown() { clear(); }

    private void tick() {
        for (Session session : sessions.values().toArray(Session[]::new)) {
            if (!session.mob.active() || !session.mob.entity().isValid() || session.mob.entity().isDead()) {
                close(session.mob);
            } else update(session);
        }
    }

    private void update(Session session) {
        MobInstance mob = session.mob;
        BossBarDefinition definition = mob.definition().bossBar();
        AttributeInstance health = mob.entity().getAttribute(Attribute.MAX_HEALTH);
        double maximum = health == null ? mob.definition().health() : health.getValue();
        session.bar.setProgress(Math.clamp(mob.entity().getHealth() / maximum, 0, 1));
        session.bar.setTitle(title(mob));
        Location center = mob.entity().getLocation();
        double rangeSquared = definition.range() * definition.range();
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            boolean visible = viewer.getWorld().equals(center.getWorld())
                    && viewer.getLocation().distanceSquared(center) <= rangeSquared;
            if (visible && !session.bar.getPlayers().contains(viewer)) session.bar.addPlayer(viewer);
            else if (!visible && session.bar.getPlayers().contains(viewer)) session.bar.removePlayer(viewer);
        }
    }

    private static String title(MobInstance mob) {
        String raw = mob.definition().bossBar().title()
                .replace("<mob.name>", mob.entity().getName())
                .replace("<mob.id>", mob.definition().id())
                .replace("<mob.health>", Integer.toString((int) Math.ceil(mob.entity().getHealth())))
                .replace("<mob.max_health>", Integer.toString((int) Math.ceil(mob.definition().health())));
        return PlainTextComponentSerializer.plainText().serialize(ComponentUtils.deserialize(raw));
    }

    private void stopIfEmpty() {
        if (sessions.isEmpty() && task != null) {
            task.cancel();
            task = null;
        }
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("BossBarService must run on the server thread");
    }

    private record Session(MobInstance mob, BossBar bar) { }
}
