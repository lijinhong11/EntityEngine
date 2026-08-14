package io.github.lijinhong11.entityengine.core.integration.mythic.components;

import io.github.lijinhong11.entityengine.core.model.ConditionCall;
import io.github.lijinhong11.entityengine.core.model.MechanicCall;
import io.github.lijinhong11.entityengine.core.model.TargeterCall;
import io.github.lijinhong11.entityengine.core.skill.ConditionRegistry;
import io.github.lijinhong11.entityengine.core.skill.MechanicRegistry;
import io.github.lijinhong11.entityengine.core.skill.SkillContext;
import io.github.lijinhong11.entityengine.core.skill.SkillInvocation;
import io.github.lijinhong11.entityengine.core.skill.SkillRecursionGuard;
import io.github.lijinhong11.entityengine.core.skill.TargetSelection;
import io.github.lijinhong11.entityengine.core.skill.TargeterRegistry;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.adapters.AbstractLocation;
import io.lumine.mythic.api.config.MythicLineConfig;
import io.lumine.mythic.api.skills.SkillMetadata;
import io.lumine.mythic.bukkit.BukkitAdapter;
import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Deferred access to EntityEngine registries for components constructed during Mythic's load phase. */
public final class EntityEngineComponents {
    private static volatile MechanicRegistry mechanics;
    private static volatile TargeterRegistry targeters;
    private static volatile ConditionRegistry conditions;

    private EntityEngineComponents() { }

    public static void bind(MechanicRegistry mechanicRegistry, TargeterRegistry targeterRegistry,
                            ConditionRegistry conditionRegistry) {
        mechanics = mechanicRegistry;
        targeters = targeterRegistry;
        conditions = conditionRegistry;
    }

    public static Call call(MythicLineConfig config) {
        String name = config.getString(new String[]{"component", "name", "c"}, "").trim();
        if (name.isEmpty()) throw new IllegalArgumentException("ee component requires component=NAME");
        if (name.indexOf(':') >= 0) throw new IllegalArgumentException("ee component names must be local and unqualified");
        Map<String, String> args = new LinkedHashMap<>();
        config.entrySet().forEach(entry -> {
            String key = entry.getKey().toLowerCase(java.util.Locale.ROOT);
            if (!key.equals("component") && !key.equals("name") && !key.equals("c") && !key.equals("subject")) {
                args.put(key, entry.getValue());
            }
        });
        return new Call(name, Map.copyOf(args), config.getLine());
    }

    public static SkillContext context(SkillMetadata metadata, String subject) {
        if (metadata == null || metadata.getCaster() == null || metadata.getCaster().getEntity() == null) {
            throw new IllegalArgumentException("EntityEngine components require an entity caster");
        }
        Entity caster = metadata.getCaster().getEntity().getBukkitEntity();
        Entity trigger = metadata.getTrigger() == null ? null : metadata.getTrigger().getBukkitEntity();
        List<Entity> entities = metadata.getEntityTargets().stream().map(AbstractEntity::getBukkitEntity).toList();
        List<Location> locations = metadata.getLocationTargets().stream().map(BukkitAdapter::adapt).toList();
        Entity initial = switch (subject.toLowerCase(java.util.Locale.ROOT)) {
            case "caster" -> caster;
            case "trigger" -> trigger;
            case "target", "targets" -> entities.isEmpty() ? null : entities.getFirst();
            default -> throw new IllegalArgumentException("Unsupported EntityEngine subject: " + subject);
        };
        Location origin = metadata.getOrigin() == null ? caster.getLocation() : BukkitAdapter.adapt(metadata.getOrigin());
        Map<String, Object> variables = new LinkedHashMap<>();
        metadata.getMetadata("__entityengine_bridge_depth").ifPresent(value ->
                variables.put("__entityengine_bridge_depth", value));
        SkillInvocation invocation = new SkillInvocation("__mythic_component", caster, trigger, initial, origin, variables);
        SkillContext context = new SkillContext(invocation, 1000);
        context.setTargets(entities, locations);
        if (!subject.equalsIgnoreCase("target") && !subject.equalsIgnoreCase("targets")) {
            context.setTargets(initial == null ? List.of() : List.of(initial), List.of());
        }
        return context;
    }

    public static io.github.lijinhong11.entityengine.core.skill.Mechanic mechanic(Call call) {
        if (mechanics == null) throw new IllegalStateException("EntityEngine mechanic registry is not ready");
        return mechanics.compile(new MechanicCall("ee:" + call.name(), call.args(), call.source()));
    }

    public static io.github.lijinhong11.entityengine.core.skill.Targeter targeter(Call call) {
        if (targeters == null) throw new IllegalStateException("EntityEngine targeter registry is not ready");
        return targeters.compile(new TargeterCall("ee:" + call.name(), call.args(), call.source()));
    }

    public static io.github.lijinhong11.entityengine.core.skill.Condition condition(Call call) {
        if (conditions == null) throw new IllegalStateException("EntityEngine condition registry is not ready");
        return conditions.compile(new ConditionCall("ee:" + call.name(), call.args(), false, call.source()));
    }

    public static TargetSelection select(Call call, SkillMetadata metadata) {
        if (!SkillRecursionGuard.enter()) throw new IllegalStateException("Cross-engine recursion limit exceeded");
        try { return targeter(call).select(context(metadata, "target")); }
        finally { SkillRecursionGuard.exit(); }
    }

    public record Call(String name, Map<String, String> args, String source) { }
}
