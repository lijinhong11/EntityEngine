package io.github.lijinhong11.entityengine.core.skill;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.function.Predicate;

/** Registers runtime components that only depend on Bukkit. */
public final class BuiltinSkillComponents {
    private BuiltinSkillComponents() { }

    public static void register(JavaPlugin plugin, SkillExecutor executor, MechanicRegistry mechanics,
                                TargeterRegistry targeters, ConditionRegistry conditions,
                                Predicate<Entity> managedMob, Function<Entity, String> managedDefinitionId) {
        Objects.requireNonNull(plugin, "plugin");
        Objects.requireNonNull(executor, "executor");
        Objects.requireNonNull(managedMob, "managedMob");
        Objects.requireNonNull(managedDefinitionId, "managedDefinitionId");
        PlaceholderResolver placeholders = new PlaceholderResolver();
        registerTargeters(targeters);
        registerConditions(conditions, managedMob, managedDefinitionId);
        registerMechanics(plugin, executor, mechanics, placeholders);
    }

    private static void registerTargeters(TargeterRegistry registry) {
        registry.register("self", args -> context -> TargetSelection.entities(List.of(context.caster())));
        registry.register("target", args -> context -> entity(context.target()));
        registry.register("victim", args -> context -> entity(context.target()));
        registry.register("trigger", args -> context -> entity(context.trigger()));
        registry.register("attacker", args -> context -> entity(context.trigger()));
        registry.register("location", args -> context -> TargetSelection.location(context.origin()));
        registry.register("origin", args -> context -> TargetSelection.location(context.origin()));
        registry.register("forward", args -> {
            double distance = number(args, "distance", 1, 0, Double.MAX_VALUE);
            return context -> TargetSelection.location(context.origin().add(context.origin().getDirection().normalize().multiply(distance)));
        });
        registry.register("randomlocation", args -> {
            double radius = number(args, "r", 5, 0, Double.MAX_VALUE);
            return context -> {
                double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                double distance = Math.sqrt(ThreadLocalRandom.current().nextDouble()) * radius;
                return TargetSelection.location(context.origin().add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance));
            };
        });
        registry.register("nearestplayer", args -> nearby(args, Player.class, true));
        registry.register("playersinradius", args -> nearby(args, Player.class, false));
        registry.register("entitiesinradius", args -> nearby(args, Entity.class, false));
        registry.register("livinginradius", args -> nearby(args, LivingEntity.class, false));
    }

    private static Targeter nearby(Map<String, String> args, Class<? extends Entity> type, boolean nearest) {
        double radius = number(args, "r", 10, 0, Double.MAX_VALUE);
        return context -> {
            Location origin = context.origin();
            List<Entity> found = new ArrayList<>();
            for (Entity candidate : origin.getWorld().getNearbyEntities(origin, radius, radius, radius)) {
                if (type.isInstance(candidate) && !candidate.equals(context.caster())) found.add(candidate);
            }
            found.sort((a, b) -> Double.compare(a.getLocation().distanceSquared(origin), b.getLocation().distanceSquared(origin)));
            return TargetSelection.entities(nearest && !found.isEmpty() ? List.of(found.getFirst()) : found);
        };
    }

    private static void registerConditions(ConditionRegistry registry, Predicate<Entity> managedMob,
                                           Function<Entity, String> definitionId) {
        registry.register("health", args -> {
            Range range = range(args, false);
            return context -> context.target() instanceof LivingEntity living && range.contains(living.getHealth());
        });
        registry.register("healthpercent", args -> {
            Range range = range(args, true);
            return context -> context.target() instanceof LivingEntity living
                    && range.contains(living.getHealth() / living.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue() * 100);
        });
        registry.register("distance", args -> {
            Range range = range(args, false);
            return context -> context.target() != null && context.target().getWorld().equals(context.origin().getWorld())
                    && range.contains(context.target().getLocation().distance(context.origin()));
        });
        registry.register("inworld", args -> {
            String world = required(args, "world");
            return context -> context.target() != null && context.target().getWorld().getName().equalsIgnoreCase(world);
        });
        registry.register("chance", args -> {
            double chance = chance(args, "chance", 1);
            return context -> ThreadLocalRandom.current().nextDouble() < chance;
        });
        registry.register("haspermission", args -> {
            String permission = required(args, "permission");
            return context -> context.target() instanceof Player player && player.hasPermission(permission);
        });
        registry.register("isplayer", args -> context -> context.target() instanceof Player);
        registry.register("ismob", args -> context -> context.target() != null && managedMob.test(context.target()));
        registry.register("mobtype", args -> {
            String type = required(args, "type");
            return context -> context.target() != null && type.equalsIgnoreCase(definitionId.apply(context.target()));
        });
        registry.register("targetexists", args -> context -> context.target() != null || !context.locationTargets().isEmpty());
        registry.register("variableequals", args -> {
            String name = required(args, "name");
            String value = required(args, "value");
            return context -> value.equals(String.valueOf(context.variables().get(name)));
        });
        registry.register("variableisset", args -> {
            String name = required(args, "name");
            return context -> context.variables().containsKey(name);
        });
    }

    private static void registerMechanics(JavaPlugin plugin, SkillExecutor executor, MechanicRegistry registry,
                                          PlaceholderResolver placeholders) {
        registry.register("message", args -> {
            String message = text(args, "message", "text");
            return context -> eachPlayer(context, player -> player.sendMessage(placeholders.resolve(message, context)));
        });
        registry.register("broadcast", args -> {
            String message = text(args, "message", "text");
            return context -> { Bukkit.broadcastMessage(placeholders.resolve(message, context)); return SkillResult.SUCCESS; };
        });
        registry.register("command", args -> {
            String command = text(args, "command", "cmd");
            return context -> { Bukkit.dispatchCommand(Bukkit.getConsoleSender(), stripSlash(placeholders.resolve(command, context))); return SkillResult.SUCCESS; };
        });
        registry.register("playercommand", args -> {
            String command = text(args, "command", "cmd");
            return context -> eachPlayer(context, player -> player.performCommand(stripSlash(placeholders.resolve(command, context))));
        });
        registry.register("sound", args -> {
            Sound sound = Registry.SOUNDS.get(NamespacedKey.minecraft(required(args, "sound").toLowerCase(Locale.ROOT)));
            if (sound == null) throw new IllegalArgumentException("Unknown sound: " + required(args, "sound"));
            float volume = (float) number(args, "volume", 1, 0, Float.MAX_VALUE);
            float pitch = (float) number(args, "pitch", 1, 0, 2);
            return context -> eachLocation(context, location -> location.getWorld().playSound(location, sound, volume, pitch));
        });
        registry.register("particle", args -> {
            Particle particle = enumValue(Particle.class, required(args, "particle"));
            int count = integer(args, "count", 1, 0, Integer.MAX_VALUE);
            return context -> eachLocation(context, location -> location.getWorld().spawnParticle(particle, location, count));
        });
        registerDamage(registry, "damage");
        registerDamage(registry, "basedamage");
        registry.register("heal", args -> {
            double amount = number(args, "amount", 1, 0, Double.MAX_VALUE);
            return context -> eachLiving(context, target -> target.setHealth(Math.min(maxHealth(target), target.getHealth() + amount)));
        });
        registry.register("sethealth", args -> {
            double amount = number(args, "amount", 1, 0, Double.MAX_VALUE);
            return context -> eachLiving(context, target -> target.setHealth(Math.min(maxHealth(target), amount)));
        });
        registry.register("potion", args -> {
            PotionEffectType type = potion(required(args, "type"));
            int duration = integer(args, "duration", 100, 1, Integer.MAX_VALUE);
            int amplifier = integer(args, "amplifier", 0, 0, 255);
            return context -> eachLiving(context, target -> target.addPotionEffect(new PotionEffect(type, duration, amplifier)));
        });
        registry.register("removeeffect", args -> {
            PotionEffectType type = potion(required(args, "type"));
            return context -> eachLiving(context, target -> target.removePotionEffect(type));
        });
        registry.register("teleport", args -> context -> {
            Location destination = context.locationTargets().isEmpty() ? context.origin() : context.locationTargets().getFirst();
            return eachEntity(context, target -> target.teleport(destination));
        });
        registry.register("velocity", BuiltinSkillComponents::velocity);
        registry.register("throw", BuiltinSkillComponents::velocity);
        registry.register("ignite", args -> {
            int ticks = integer(args, "ticks", integer(args, "duration", 100, 0, Integer.MAX_VALUE), 0, Integer.MAX_VALUE);
            return context -> eachEntity(context, target -> target.setFireTicks(ticks));
        });
        registry.register("lightning", args -> context -> eachLocation(context, location -> location.getWorld().strikeLightning(location)));
        registry.register("explosion", args -> {
            float power = (float) number(args, "power", 2, 0, Float.MAX_VALUE);
            boolean fire = bool(args, "fire", false);
            boolean breakBlocks = bool(args, "breakblocks", false);
            return context -> eachLocation(context, location -> location.getWorld().createExplosion(location, power, fire, breakBlocks, context.caster()));
        });
        registry.register("setname", args -> {
            String name = text(args, "name", "value");
            return context -> eachEntity(context, target -> target.setCustomName(placeholders.resolve(name, context)));
        });
        registry.register("setvariable", args -> {
            String name = required(args, "name");
            String value = required(args, "value");
            return context -> { context.variables().put(name, placeholders.resolve(value, context)); return SkillResult.SUCCESS; };
        });
        registry.register("delay", args -> context -> SkillResult.SUCCESS);
        registry.register("cancel", args -> context -> { context.cancel(); return SkillResult.CANCELLED; });
        registry.register("remove", args -> context -> eachEntity(context, Entity::remove));
        registry.register("skill", args -> {
            String id = args.containsKey("skill") ? required(args, "skill") : required(args, "id");
            return context -> executor.castNested(id, context);
        });
    }

    private static void registerDamage(MechanicRegistry registry, String name) {
        registry.register(name, args -> {
            double amount = number(args, "amount", 1, 0, Double.MAX_VALUE);
            return context -> eachLiving(context, target -> target.damage(amount, context.caster()));
        });
    }

    private static Mechanic velocity(Map<String, String> args) {
        double x = number(args, "x", 0, -Double.MAX_VALUE, Double.MAX_VALUE);
        double y = number(args, "y", 0.5, -Double.MAX_VALUE, Double.MAX_VALUE);
        double z = number(args, "z", 0, -Double.MAX_VALUE, Double.MAX_VALUE);
        double speed = number(args, "speed", 0, 0, Double.MAX_VALUE);
        return context -> eachEntity(context, target -> {
            Vector vector = speed > 0 ? context.origin().getDirection().normalize().multiply(speed).setY(y) : new Vector(x, y, z);
            target.setVelocity(vector);
        });
    }

    private static TargetSelection entity(Entity entity) {
        return entity == null ? TargetSelection.EMPTY : TargetSelection.entities(List.of(entity));
    }

    private static SkillResult eachPlayer(SkillContext context, java.util.function.Consumer<Player> action) {
        boolean found = false;
        for (Entity entity : context.entityTargets()) if (entity instanceof Player player) { action.accept(player); found = true; }
        return found ? SkillResult.SUCCESS : SkillResult.NO_TARGET;
    }

    private static SkillResult eachLiving(SkillContext context, java.util.function.Consumer<LivingEntity> action) {
        boolean found = false;
        for (Entity entity : context.entityTargets()) if (entity instanceof LivingEntity living) { action.accept(living); found = true; }
        return found ? SkillResult.SUCCESS : SkillResult.NO_TARGET;
    }

    private static SkillResult eachEntity(SkillContext context, java.util.function.Consumer<Entity> action) {
        if (context.entityTargets().isEmpty()) return SkillResult.NO_TARGET;
        context.entityTargets().forEach(action);
        return SkillResult.SUCCESS;
    }

    private static SkillResult eachLocation(SkillContext context, java.util.function.Consumer<Location> action) {
        List<Location> locations = context.locationTargets().isEmpty()
                ? context.entityTargets().stream().map(Entity::getLocation).toList() : context.locationTargets();
        if (locations.isEmpty()) return SkillResult.NO_TARGET;
        locations.forEach(action);
        return SkillResult.SUCCESS;
    }

    private static double maxHealth(LivingEntity entity) {
        return entity.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
    }

    private static PotionEffectType potion(String value) {
        PotionEffectType result = PotionEffectType.getByName(value.toUpperCase(Locale.ROOT));
        if (result == null) throw new IllegalArgumentException("Unknown potion effect: " + value);
        return result;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
        try { return Enum.valueOf(type, value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException exception) { throw new IllegalArgumentException("Unknown " + type.getSimpleName() + ": " + value); }
    }

    private static String text(Map<String, String> args, String primary, String alternate) {
        String value = args.get(primary);
        return value != null ? value : required(args, alternate);
    }

    private static String required(Map<String, String> args, String key) {
        String value = args.get(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing argument: " + key);
        return value;
    }

    private static double number(Map<String, String> args, String key, double fallback, double min, double max) {
        String raw = args.get(key);
        double value;
        try { value = raw == null ? fallback : Double.parseDouble(raw); }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("Invalid number for " + key + ": " + raw); }
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException(key + " is out of range");
        return value;
    }

    private static int integer(Map<String, String> args, String key, int fallback, int min, int max) {
        String raw = args.get(key);
        int value;
        try { value = raw == null ? fallback : Integer.parseInt(raw); }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("Invalid integer for " + key + ": " + raw); }
        if (value < min || value > max) throw new IllegalArgumentException(key + " is out of range");
        return value;
    }

    private static boolean bool(Map<String, String> args, String key, boolean fallback) {
        String raw = args.get(key);
        if (raw == null) return fallback;
        if (raw.equalsIgnoreCase("true")) return true;
        if (raw.equalsIgnoreCase("false")) return false;
        throw new IllegalArgumentException("Invalid boolean for " + key + ": " + raw);
    }

    private static double chance(Map<String, String> args, String key, double fallback) {
        double value = number(args, key, fallback, 0, 100);
        return value > 1 ? value / 100 : value;
    }

    private static Range range(Map<String, String> args, boolean percentage) {
        double minimum = args.containsKey("above") ? number(args, "above", 0, -Double.MAX_VALUE, Double.MAX_VALUE)
                : number(args, "min", 0, -Double.MAX_VALUE, Double.MAX_VALUE);
        double maximum = args.containsKey("below") ? number(args, "below", Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE)
                : number(args, "max", percentage ? 100 : Double.MAX_VALUE, -Double.MAX_VALUE, Double.MAX_VALUE);
        if (minimum > maximum) throw new IllegalArgumentException("min must not exceed max");
        return new Range(minimum, maximum);
    }

    private static String stripSlash(String command) { return command.startsWith("/") ? command.substring(1) : command; }
    private record Range(double minimum, double maximum) { boolean contains(double value) { return value >= minimum && value <= maximum; } }
}
