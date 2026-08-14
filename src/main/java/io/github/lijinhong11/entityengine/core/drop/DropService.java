package io.github.lijinhong11.entityengine.core.drop;

import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.api.DropApi;
import io.github.lijinhong11.entityengine.core.api.DropContext;
import io.github.lijinhong11.entityengine.core.equipment.ItemResolver;
import io.github.lijinhong11.entityengine.core.mob.MobInstance;
import io.github.lijinhong11.entityengine.core.model.DropTableDefinition;
import io.github.lijinhong11.entityengine.core.skill.MechanicRegistry;
import io.github.lijinhong11.entityengine.core.skill.SkillContext;
import io.github.lijinhong11.entityengine.core.skill.SkillResult;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import io.github.lijinhong11.entityengine.core.skill.SkillReference;
import io.github.lijinhong11.entityengine.core.skill.SkillRecursionGuard;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Logger;

public final class DropService implements DropApi {
    public static final int MAX_DEPTH = 16;

    private final DefinitionRegistry definitions;
    private final ItemResolver resolver;
    private final JavaPlugin plugin;
    private final Logger logger;
    private final ExternalContentProvider external;

    public DropService(DefinitionRegistry definitions, ItemResolver resolver, JavaPlugin plugin) {
        this(definitions, resolver, plugin, plugin.getLogger(), ExternalContentProvider.NONE);
    }

    public DropService(DefinitionRegistry definitions, ItemResolver resolver, JavaPlugin plugin,
                       ExternalContentProvider external) {
        this(definitions, resolver, plugin, plugin.getLogger(), external);
    }

    public DropService(DefinitionRegistry definitions, ItemResolver resolver, JavaPlugin plugin, Logger logger) {
        this(definitions, resolver, plugin, logger, ExternalContentProvider.NONE);
    }

    public DropService(DefinitionRegistry definitions, ItemResolver resolver, JavaPlugin plugin, Logger logger,
                       ExternalContentProvider external) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.resolver = resolver;
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.external = Objects.requireNonNull(external, "external");
    }

    @Override public Set<String> ids() {
        Set<String> result = new java.util.TreeSet<>();
        definitions.snapshot().drops().values().forEach(drop -> result.add("ee:" + drop.id()));
        external.dropIds().forEach(id -> result.add("mm:" + id));
        return java.util.Collections.unmodifiableSet(result);
    }

    @Override public boolean exists(String id) { return resolveReference(id) != null; }

    @Override public boolean drop(String id, DropContext context) {
        requireMainThread();
        Reference reference = resolveReference(id);
        if (reference == null) return false;
        if (!reference.local()) {
            if (!SkillRecursionGuard.enter()) return false;
            try { return external.drop(reference.id(), context); }
            finally { SkillRecursionGuard.exit(); }
        }
        Resolved resolved = new Resolved();
        if (!resolve(reference.id(), context, resolved, 0, new HashSet<>())) return false;
        resolved.items.forEach(item -> context.location().getWorld().dropItemNaturally(context.location(), item));
        if (resolved.experience > 0) context.location().getWorld().spawn(context.location(), org.bukkit.entity.ExperienceOrb.class,
                orb -> orb.setExperience(resolved.experience));
        for (String command : resolved.commands) dispatch(command, context, reference.id());
        return true;
    }

    public void applyDeathDrops(MobInstance mob, EntityDeathEvent event) {
        requireMainThread();
        if (mob.definition().options().preventOtherDrops()) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
        Resolved resolved = new Resolved();
        DropContext context = new DropContext(mob.entity(),
                mob.lastKiller().orElse(null), event.getEntity().getLocation());
        for (String table : mob.definition().drops()) {
            Reference reference = resolveReference(table);
            if (reference == null) continue;
            if (reference.local()) resolve(reference.id(), context, resolved, 0, new HashSet<>());
            else if (SkillRecursionGuard.enter()) try { external.drop(reference.id(), context); }
            finally { SkillRecursionGuard.exit(); }
        }
        event.getDrops().addAll(resolved.items);
        event.setDroppedExp(Math.max(0, event.getDroppedExp() + resolved.experience));
        for (String command : resolved.commands) dispatch(command, mob, event.getEntity().getLocation());
    }

    public boolean drop(String table, MobInstance mob, Location location) {
        return drop(table, new DropContext(mob.entity(), mob.entity(), location));
    }

    public void registerMechanic(MechanicRegistry mechanics, java.util.function.Function<Entity, MobInstance> mobs) {
        mechanics.register("drop", args -> {
            String table = requiredEither(args, "table", "name");
            return context -> {
                List<Location> locations = locations(context);
                if (locations.isEmpty()) return SkillResult.NO_TARGET;
                boolean success = false;
                for (Location location : locations) success |= drop(table,
                        new DropContext(context.caster(), context.trigger(), location));
                return success ? SkillResult.SUCCESS : SkillResult.ERROR;
            };
        });
    }

    private boolean resolve(String id, DropContext context, Resolved output, int depth, Set<String> path) {
        if (depth >= MAX_DEPTH) {
            logger.warning("Drop table depth limit reached at " + id);
            return false;
        }
        String key = id.toLowerCase(Locale.ROOT);
        if (!path.add(key)) {
            logger.warning("Drop table cycle ignored at " + id);
            return false;
        }
        DropTableDefinition table = definitions.snapshot().dropTable(id).orElse(null);
        if (table == null) {
            logger.warning("Unknown drop table: " + id);
            path.remove(key);
            return false;
        }
        List<DropTableDefinition.DropEntry> candidates = new ArrayList<>();
        for (DropTableDefinition.DropEntry entry : table.entries()) {
            if (ThreadLocalRandom.current().nextDouble() < chance(entry)) candidates.add(entry);
        }
        Collections.shuffle(candidates);
        int requested = random(table.minItems(), table.maxItems());
        for (int index = 0; index < Math.min(requested, candidates.size()); index++) {
            DropTableDefinition.DropEntry entry = candidates.get(index);
            if (entry instanceof DropTableDefinition.ItemDrop item) {
                resolveItem(item.item(), random(item.min(), item.max())).ifPresent(output.items::add);
            } else if (entry instanceof DropTableDefinition.ExperienceDrop experience) {
                output.experience += random(experience.min(), experience.max());
            } else if (entry instanceof DropTableDefinition.CommandDrop command) {
                output.commands.add(command.command());
            } else if (entry instanceof DropTableDefinition.TableDrop nested) {
                Reference reference = resolveReference(nested.table());
                if (reference != null && reference.local()) resolve(reference.id(), context, output, depth + 1, path);
                else if (reference != null && SkillRecursionGuard.enter()) try { external.drop(reference.id(), context); }
                finally { SkillRecursionGuard.exit(); }
            }
        }
        path.remove(key);
        return true;
    }

    private Reference resolveReference(String raw) {
        SkillReference reference;
        try { reference = SkillReference.parse(raw); }
        catch (IllegalArgumentException exception) { return null; }
        boolean local = definitions.snapshot().dropTable(reference.id()).isPresent();
        return switch (reference.namespace()) {
            case LOCAL -> local ? new Reference(true, reference.id()) : null;
            case MYTHIC -> external.dropIds().contains(reference.id()) ? new Reference(false, reference.id()) : null;
            case UNQUALIFIED -> local ? new Reference(true, reference.id())
                    : external.dropIds().contains(reference.id()) ? new Reference(false, reference.id()) : null;
        };
    }

    private record Reference(boolean local, String id) { }

    private java.util.Optional<ItemStack> resolveItem(String id, int amount) {
        Material material = Material.matchMaterial(id);
        ItemStack item = material != null && material.isItem() ? new ItemStack(material) : null;
        if (item == null && resolver != null) item = resolver.resolve(id).map(ItemStack::clone).orElse(null);
        if (item == null) {
            logger.warning("Unknown drop item: " + id);
            return java.util.Optional.empty();
        }
        item.setAmount(amount);
        return java.util.Optional.of(item);
    }

    private void dispatch(String raw, MobInstance mob, Location location) {
        String command = placeholders(raw, mob, location);
        if (command.startsWith("/")) command = command.substring(1);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    private void dispatch(String raw, DropContext context, String tableId) {
        Entity caster = context.caster();
        Entity trigger = context.trigger();
        Location location = context.location();
        String command = raw.replace("<mob.id>", tableId)
                .replace("<mob.name>", caster == null ? "" : caster.getName())
                .replace("<killer.name>", trigger == null ? "" : trigger.getName())
                .replace("%player%", trigger == null ? "" : trigger.getName())
                .replace("<world>", location.getWorld().getName())
                .replace("<x>", Integer.toString(location.getBlockX()))
                .replace("<y>", Integer.toString(location.getBlockY()))
                .replace("<z>", Integer.toString(location.getBlockZ()));
        if (command.startsWith("/")) command = command.substring(1);
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
    }

    private static String placeholders(String text, MobInstance mob, Location location) {
        String killer = mob.lastKiller().map(Entity::getName).orElse("");
        return text.replace("<mob.id>", mob.definition().id())
                .replace("<mob.name>", mob.entity().getName()).replace("<killer.name>", killer)
                .replace("%player%", killer).replace("<world>", location.getWorld().getName())
                .replace("<x>", Integer.toString(location.getBlockX()))
                .replace("<y>", Integer.toString(location.getBlockY()))
                .replace("<z>", Integer.toString(location.getBlockZ()));
    }

    private static double chance(DropTableDefinition.DropEntry entry) {
        return switch (entry) {
            case DropTableDefinition.ItemDrop item -> item.chance();
            case DropTableDefinition.ExperienceDrop experience -> experience.chance();
            case DropTableDefinition.CommandDrop command -> command.chance();
            case DropTableDefinition.TableDrop table -> table.chance();
        };
    }

    private static int random(int min, int max) {
        return min == max ? min : (int) ThreadLocalRandom.current().nextLong(min, (long) max + 1);
    }

    private static String requiredEither(Map<String, String> args, String first, String second) {
        String value = args.get(first);
        if (value == null || value.isBlank()) value = args.get(second);
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing argument: " + first);
        return value;
    }

    private static List<Location> locations(SkillContext context) {
        if (!context.locationTargets().isEmpty()) return context.locationTargets();
        if (!context.entityTargets().isEmpty()) return context.entityTargets().stream().map(Entity::getLocation).toList();
        return List.of(context.origin());
    }

    private void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("DropService must run on the server thread");
    }

    private static final class Resolved {
        private final List<ItemStack> items = new ArrayList<>();
        private final List<String> commands = new ArrayList<>();
        private int experience;
    }
}
