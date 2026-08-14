package io.github.lijinhong11.entityengine.core.mob;

import io.github.lijinhong11.entityengine.core.model.TriggeredSkill;
import io.github.lijinhong11.entityengine.core.skill.ConditionRegistry;
import io.github.lijinhong11.entityengine.core.skill.SkillContext;
import io.github.lijinhong11.entityengine.core.skill.SkillExecutor;
import io.github.lijinhong11.entityengine.core.skill.SkillInvocation;
import io.github.lijinhong11.entityengine.core.skill.TargetSelection;
import io.github.lijinhong11.entityengine.core.skill.TargeterRegistry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class TriggerDispatcher {
    private final SkillExecutor executor;
    private final TargeterRegistry targeters;
    private final ConditionRegistry conditions;

    public TriggerDispatcher(SkillExecutor executor, TargeterRegistry targeters, ConditionRegistry conditions) {
        this.executor = java.util.Objects.requireNonNull(executor, "executor");
        this.targeters = java.util.Objects.requireNonNull(targeters, "targeters");
        this.conditions = java.util.Objects.requireNonNull(conditions, "conditions");
    }

    public void dispatch(MobInstance mob, TriggeredSkill.TriggerType type, Entity trigger, Entity target,
                         Map<String, Object> variables) {
        requireMainThread();
        if (!mob.active() && type != TriggeredSkill.TriggerType.DEATH && type != TriggeredSkill.TriggerType.DESPAWN) return;
        for (TriggeredSkill binding : mob.definition().skills()) {
            if (binding.trigger() == type) invoke(mob, binding, trigger, target, variables);
        }
    }

    public void tick(MobInstance mob, long tick) {
        for (TriggeredSkill binding : mob.definition().skills()) {
            if (binding.trigger() == TriggeredSkill.TriggerType.TIMER) {
                long next = mob.nextTriggerTick().computeIfAbsent(binding, ignored -> tick + binding.intervalTicks().orElse(1));
                if (tick >= next) {
                    mob.nextTriggerTick().put(binding, tick + Math.max(1, binding.intervalTicks().orElse(1)));
                    invoke(mob, binding, null, null, Map.of("tick", tick));
                }
            } else if (binding.trigger() == TriggeredSkill.TriggerType.PLAYER_ENTER_RANGE
                    || binding.trigger() == TriggeredSkill.TriggerType.PLAYER_LEAVE_RANGE) {
                tickRange(mob, binding);
            }
        }
    }

    private void tickRange(MobInstance mob, TriggeredSkill binding) {
        double radius = radius(binding);
        double squared = radius * radius;
        Location location = mob.entity().getLocation();
        Set<UUID> current = new HashSet<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld().equals(location.getWorld()) && player.getLocation().distanceSquared(location) <= squared) {
                current.add(player.getUniqueId());
            }
        }
        Set<UUID> previous = mob.playersInRange(binding);
        if (binding.trigger() == TriggeredSkill.TriggerType.PLAYER_ENTER_RANGE) {
            for (UUID id : current) if (!previous.contains(id)) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) invoke(mob, binding, player, player, Map.of("player", player));
            }
        } else {
            for (UUID id : Set.copyOf(previous)) if (!current.contains(id)) {
                Player player = Bukkit.getPlayer(id);
                invoke(mob, binding, player, player, player == null ? Map.of("player_id", id.toString()) : Map.of("player", player));
            }
        }
        previous.clear();
        previous.addAll(current);
    }

    private void invoke(MobInstance mob, TriggeredSkill binding, Entity trigger, Entity initialTarget,
                        Map<String, Object> variables) {
        if (ThreadLocalRandom.current().nextDouble() >= binding.chance()) return;
        Map<String, Object> values = new HashMap<>(variables);
        values.put("mob_id", mob.definition().id());
        values.put("instance_id", mob.instanceId().toString());
        SkillInvocation invocation = new SkillInvocation(binding.skillId(), mob.entity(), trigger, initialTarget,
                mob.entity().getLocation(), values);
        SkillContext conditionContext = new SkillContext(invocation, SkillExecutor.DEFAULT_BUDGET);
        try {
            TargetSelection selected = targeters.compile(binding.targeter()).select(conditionContext);
            conditionContext.setTargets(selected.entities(), selected.locations());
            for (var condition : binding.conditions()) if (!conditions.compile(condition).test(conditionContext)) return;
        } catch (RuntimeException exception) {
            Bukkit.getLogger().warning("Failed to evaluate trigger binding " + binding.skillId() + ": " + exception.getMessage());
            return;
        }
        Entity selectedTarget = conditionContext.target() != null ? conditionContext.target() : initialTarget;
        Location selectedOrigin = conditionContext.locationTargets().isEmpty()
                ? mob.entity().getLocation() : conditionContext.locationTargets().getFirst();
        executor.cast(new SkillInvocation(binding.skillId(), mob.entity(), trigger, selectedTarget,
                selectedOrigin, values));
    }

    private static double radius(TriggeredSkill binding) {
        String raw = binding.targeter().args().getOrDefault("r", binding.targeter().args().getOrDefault("radius", "10"));
        try { return Math.max(0, Double.parseDouble(raw)); }
        catch (NumberFormatException ignored) { return 10; }
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Triggers must be dispatched on the server thread");
    }
}
