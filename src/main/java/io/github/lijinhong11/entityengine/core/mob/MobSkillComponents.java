package io.github.lijinhong11.entityengine.core.mob;

import io.github.lijinhong11.entityengine.core.bossbar.BossBarService;
import io.github.lijinhong11.entityengine.core.equipment.EquipmentService;
import io.github.lijinhong11.entityengine.core.skill.MechanicRegistry;
import io.github.lijinhong11.entityengine.core.skill.SkillContext;
import io.github.lijinhong11.entityengine.core.skill.SkillResult;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MobSkillComponents {
    private MobSkillComponents() { }

    public static void register(MechanicRegistry mechanics, MobService mobs, EquipmentService equipment,
                                BossBarService bossBars) {
        mechanics.register("summon", args -> {
            String type = required(args, "type");
            int amount = integer(args, "amount", 1, 1, 100);
            double radius = number(args, "radius", number(args, "r", 0, 0, 1000), 0, 1000);
            return context -> {
                boolean spawned = false;
                for (Location base : locations(context)) for (int count = 0; count < amount; count++) {
                    Location location = base.clone();
                    if (radius > 0) location.add((Math.random() * 2 - 1) * radius, 0, (Math.random() * 2 - 1) * radius);
                    spawned |= mobs.spawn(type, location).isPresent();
                }
                return spawned ? SkillResult.SUCCESS : SkillResult.ERROR;
            };
        });
        mechanics.register("projectile", args -> {
            EntityType type = enumValue(EntityType.class, required(args, "type"));
            double velocity = number(args, "velocity", 1, 0, 100);
            double damage = number(args, "damage", 0, 0, Double.MAX_VALUE);
            if (!type.isSpawnable()) throw new IllegalArgumentException("Projectile type is not spawnable: " + type);
            return context -> {
                List<Location> destinations = locations(context);
                if (destinations.isEmpty()) return SkillResult.NO_TARGET;
                for (Location destination : destinations) {
                    Location origin = context.caster() instanceof LivingEntity living
                            ? living.getEyeLocation() : context.caster().getLocation();
                    Entity entity = origin.getWorld().spawnEntity(origin, type);
                    if (!(entity instanceof Projectile projectile)) {
                        entity.remove();
                        return SkillResult.ERROR;
                    }
                    Vector direction = destination.toVector().subtract(origin.toVector());
                    if (direction.lengthSquared() == 0) direction = origin.getDirection();
                    entity.setVelocity(direction.normalize().multiply(velocity));
                    if (context.caster() instanceof org.bukkit.projectiles.ProjectileSource shooter) {
                        projectile.setShooter(shooter);
                    }
                    if (damage > 0 && entity instanceof org.bukkit.entity.AbstractArrow arrow) arrow.setDamage(damage);
                }
                return SkillResult.SUCCESS;
            };
        });
        mechanics.register("equip", args -> {
            EquipmentSlot slot = enumValue(EquipmentSlot.class, required(args, "slot").replace("offhand", "off_hand"));
            String item = required(args, "item");
            int amount = integer(args, "amount", 1, 1, 99);
            return context -> equipment.resolve(item, amount).map(stack -> {
                boolean applied = false;
                for (Entity target : context.entityTargets()) if (target instanceof LivingEntity living && living.getEquipment() != null) {
                    living.getEquipment().setItem(slot, stack.clone());
                    applied = true;
                }
                return applied ? SkillResult.SUCCESS : SkillResult.NO_TARGET;
            }).orElse(SkillResult.ERROR);
        });
        mechanics.register("bossbar", args -> {
            String action = args.getOrDefault("action", "show");
            return context -> {
                MobInstance mob = mobs.instance(context.caster().getUniqueId()).orElse(null);
                if (mob == null) return SkillResult.ERROR;
                if (action.equalsIgnoreCase("show") || action.equalsIgnoreCase("open")) bossBars.open(mob);
                else if (action.equalsIgnoreCase("hide") || action.equalsIgnoreCase("close")) bossBars.close(mob);
                else return SkillResult.ERROR;
                return SkillResult.SUCCESS;
            };
        });
    }

    private static List<Location> locations(SkillContext context) {
        if (!context.locationTargets().isEmpty()) return context.locationTargets();
        List<Location> result = new ArrayList<>();
        context.entityTargets().forEach(entity -> result.add(entity.getLocation()));
        if (result.isEmpty()) result.add(context.origin());
        return result;
    }

    private static String required(Map<String, String> args, String key) {
        String value = args.get(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing argument: " + key);
        return value;
    }

    private static double number(Map<String, String> args, String key, double fallback, double min, double max) {
        double value;
        try { value = args.containsKey(key) ? Double.parseDouble(args.get(key)) : fallback; }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("Invalid number for " + key); }
        if (!Double.isFinite(value) || value < min || value > max) throw new IllegalArgumentException(key + " is out of range");
        return value;
    }

    private static int integer(Map<String, String> args, String key, int fallback, int min, int max) {
        int value;
        try { value = args.containsKey(key) ? Integer.parseInt(args.get(key)) : fallback; }
        catch (NumberFormatException exception) { throw new IllegalArgumentException("Invalid integer for " + key); }
        if (value < min || value > max) throw new IllegalArgumentException(key + " is out of range");
        return value;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value) {
        try { return Enum.valueOf(type, value.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException exception) { throw new IllegalArgumentException("Unknown " + type.getSimpleName() + ": " + value); }
    }
}
