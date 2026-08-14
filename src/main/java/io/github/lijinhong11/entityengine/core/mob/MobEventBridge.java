package io.github.lijinhong11.entityengine.core.mob;

import io.github.lijinhong11.entityengine.core.drop.DropService;
import io.github.lijinhong11.entityengine.core.model.TriggeredSkill;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import org.bukkit.projectiles.ProjectileSource;

import java.util.Map;
import java.util.Objects;

public final class MobEventBridge implements Listener {
    private final MobService mobs;
    private final MobTracker tracker;
    private final TriggerDispatcher triggers;
    private final DropService drops;

    public MobEventBridge(MobService mobs, MobTracker tracker, TriggerDispatcher triggers, DropService drops) {
        this.mobs = Objects.requireNonNull(mobs, "mobs");
        this.tracker = Objects.requireNonNull(tracker, "tracker");
        this.triggers = Objects.requireNonNull(triggers, "triggers");
        this.drops = Objects.requireNonNull(drops, "drops");
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity source = event instanceof EntityDamageByEntityEvent byEntity ? attacker(byEntity.getDamager()) : null;
        MobInstance attackingMob = source == null ? null : tracker.byEntity(source.getUniqueId()).orElse(null);
        if (attackingMob != null && event instanceof EntityDamageByEntityEvent byEntity) {
            if (!(byEntity.getDamager() instanceof Projectile)) event.setDamage(attackingMob.definition().damage());
            triggers.dispatch(attackingMob, TriggeredSkill.TriggerType.ATTACK, event.getEntity(), event.getEntity(),
                    Map.of("damage", event.getDamage()));
        }
        MobInstance victim = tracker.byEntity(event.getEntity().getUniqueId()).orElse(null);
        if (victim != null) {
            victim.lastDamageSource(source);
            if (source instanceof LivingEntity living) victim.lastKiller(living);
            triggers.dispatch(victim, TriggeredSkill.TriggerType.DAMAGED, source, source,
                    Map.of("damage", event.getDamage(), "final_damage", event.getFinalDamage()));
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onDeath(EntityDeathEvent event) {
        MobInstance dead = tracker.byEntity(event.getEntity().getUniqueId()).orElse(null);
        if (dead == null) return;
        LivingEntity killer = event.getEntity().getKiller();
        if (killer == null) killer = dead.lastKiller().orElse(null);
        dead.lastKiller(killer);
        triggers.dispatch(dead, TriggeredSkill.TriggerType.DEATH, killer, killer, Map.of());
        if (killer != null) tracker.byEntity(killer.getUniqueId()).ifPresent(mob ->
                triggers.dispatch(mob, TriggeredSkill.TriggerType.KILL, event.getEntity(), event.getEntity(), Map.of()));
        drops.applyDeathDrops(dead, event);
        mobs.closeAndUnregister(dead);
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        tracker.byEntity(event.getRightClicked().getUniqueId()).ifPresent(mob ->
                triggers.dispatch(mob, TriggeredSkill.TriggerType.INTERACT, event.getPlayer(), event.getPlayer(),
                        Map.of("hand", event.getHand().name())));
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        tracker.byEntity(event.getEntity().getUniqueId()).ifPresent(mob ->
                triggers.dispatch(mob, TriggeredSkill.TriggerType.TARGET, event.getTarget(), event.getTarget(), Map.of()));
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onUnload(EntitiesUnloadEvent event) {
        for (Entity entity : event.getEntities()) tracker.byEntity(entity.getUniqueId()).ifPresent(mobs::closeAndUnregister);
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void onRemove(EntityRemoveEvent event) {
        tracker.byEntity(event.getEntity().getUniqueId()).ifPresent(mob -> {
            triggers.dispatch(mob, TriggeredSkill.TriggerType.DESPAWN, null, null, Map.of("removal", true));
            mobs.closeAndUnregister(mob);
        });
    }

    private static Entity attacker(Entity damager) {
        if (!(damager instanceof Projectile projectile)) return damager;
        ProjectileSource shooter = projectile.getShooter();
        return shooter instanceof Entity entity ? entity : damager;
    }
}
