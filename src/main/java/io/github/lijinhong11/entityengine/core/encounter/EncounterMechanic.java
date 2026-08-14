package io.github.lijinhong11.entityengine.core.encounter;

import io.github.lijinhong11.entityengine.core.mob.MobService;
import io.github.lijinhong11.entityengine.core.skill.MechanicRegistry;
import io.github.lijinhong11.entityengine.core.skill.SkillResult;
import org.bukkit.entity.Entity;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class EncounterMechanic {
    private EncounterMechanic() { }

    public static void register(MechanicRegistry mechanics, MobService mobs, EncounterService encounters) {
        mechanics.register("encounter", args -> compile(args, mobs, encounters));
    }

    private static io.github.lijinhong11.entityengine.core.skill.Mechanic compile(
            Map<String, String> args, MobService mobs, EncounterService encounters) {
        String action = args.getOrDefault("action", "start").trim().toLowerCase(Locale.ROOT);
        if (!action.equals("start") && !action.equals("stop") && !action.equals("signal"))
            throw new IllegalArgumentException("encounter action must be start, stop, or signal");
        String id = args.get("id");
        String signal = args.get("signal");
        if (action.equals("start") && (id == null || id.isBlank()))
            throw new IllegalArgumentException("encounter start requires id");
        if (action.equals("signal") && (signal == null || signal.isBlank()))
            throw new IllegalArgumentException("encounter signal requires signal");
        return context -> {
            Entity caster = context.caster();
            if (mobs.instance(caster.getUniqueId()).isEmpty()) return SkillResult.NO_TARGET;
            boolean result = switch (action) {
                case "start" -> encounters.start(Objects.requireNonNull(id), caster.getUniqueId()).isPresent();
                case "stop" -> encounters.stopByMob(caster.getUniqueId());
                default -> encounters.signalByMob(caster.getUniqueId(), Objects.requireNonNull(signal));
            };
            return result ? SkillResult.SUCCESS : SkillResult.ERROR;
        };
    }
}
