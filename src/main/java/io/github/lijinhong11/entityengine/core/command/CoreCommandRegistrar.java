package io.github.lijinhong11.entityengine.core.command;

import dev.jorel.commandapi.CommandAPI;
import dev.jorel.commandapi.CommandAPICommand;
import dev.jorel.commandapi.arguments.Argument;
import dev.jorel.commandapi.arguments.ArgumentSuggestions;
import dev.jorel.commandapi.arguments.LocationArgument;
import dev.jorel.commandapi.arguments.LocationType;
import dev.jorel.commandapi.arguments.EntitySelectorArgument;
import dev.jorel.commandapi.arguments.StringArgument;
import dev.jorel.commandapi.executors.CommandExecutor;
import dev.jorel.commandapi.executors.PlayerCommandExecutor;
import io.github.lijinhong11.entityengine.core.api.EntityEngineApi;
import io.github.lijinhong11.entityengine.core.api.MobApi;
import io.github.lijinhong11.entityengine.core.api.SkillApi;
import io.github.lijinhong11.entityengine.core.api.SpawnerApi;
import io.github.lijinhong11.entityengine.core.api.EncounterApi;
import io.github.lijinhong11.entityengine.core.config.ConfigDiagnostic;
import io.github.lijinhong11.entityengine.core.config.ConfigLoadResult;
import io.github.lijinhong11.entityengine.core.model.SpawnerDefinition;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/** Registers the complete rewritten-core command tree. */
public final class CoreCommandRegistrar {
    private static final String ROOT = "entityengine";
    private final JavaPlugin plugin;
    private final EntityEngineApi api;
    private final Supplier<ConfigLoadResult> reload;
    private final Supplier<ConfigLoadResult> validate;

    public CoreCommandRegistrar(JavaPlugin plugin, EntityEngineApi api,
                                Supplier<ConfigLoadResult> reload, Supplier<ConfigLoadResult> validate) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.api = Objects.requireNonNull(api, "api");
        this.reload = Objects.requireNonNull(reload, "reload");
        this.validate = Objects.requireNonNull(validate, "validate");
    }

    public void register() {
        new CommandAPICommand(ROOT)
                .withAliases("ee")
                .withSubcommand(info())
                .withSubcommand(loadCommand("reload", "entityengine.command.reload", reload, true))
                .withSubcommand(loadCommand("validate", "entityengine.command.validate", validate, false))
                .withSubcommand(mob())
                .withSubcommand(drop())
                .withSubcommand(skill())
                .withSubcommand(spawner())
                .withSubcommand(scene())
                .withSubcommand(encounter())
                .withSubcommand(zone())
                .executes((CommandExecutor) (sender, args) -> info(sender))
                .register();
    }

    public void unregister() {
        CommandAPI.unregister(ROOT, true);
    }

    private CommandAPICommand info() {
        return new CommandAPICommand("info")
                .withPermission("entityengine.command.info")
                .executes((CommandExecutor) (sender, args) -> info(sender));
    }

    private void info(CommandSender sender) {
        sender.sendMessage("EntityEngine " + plugin.getPluginMeta().getVersion()
                + ": " + api.mobs().ids().size() + " mobs, " + api.skills().ids().size() + " skills, "
                + api.drops().ids().size() + " drops, " + api.spawners().ids().size() + " spawners, "
                 + api.scenes().ids().size() + " scenes, " + api.encounters().ids().size() + " encounters, "
                 + api.triggerZones().ids().size() + " zones");
    }

    private CommandAPICommand loadCommand(String name, String permission, Supplier<ConfigLoadResult> operation,
                                           boolean installs) {
        return new CommandAPICommand(name).withPermission(permission).executes((sender, args) -> {
            ConfigLoadResult result = operation.get();
            report(sender, result);
            if (result.successful()) sender.sendMessage(installs
                    ? "EntityEngine configuration reloaded." : "EntityEngine configuration is valid.");
            else sender.sendMessage((installs ? "Reload rejected; the previous configuration remains active. "
                    : "Validation failed. ") + errorCount(result) + " error(s).");
        });
    }

    private CommandAPICommand mob() {
        return new CommandAPICommand("mob")
                .withSubcommand(new CommandAPICommand("spawn")
                        .withPermission("entityengine.command.mob.spawn")
                        .withArguments(mobId())
                        .withOptionalArguments(new LocationArgument("location", LocationType.PRECISE_POSITION))
                        .executesPlayer((player, args) -> {
                            String id = args.getUnchecked("mob");
                            Location location = args.getUnchecked("location");
                            boolean spawned = api.mobs().spawn(id, location == null ? player.getLocation() : location).isPresent();
                            player.sendMessage(spawned ? "Spawned mob " + id + "." : "Could not spawn mob " + id + ".");
                        }))
                .withSubcommand(new CommandAPICommand("remove")
                        .withPermission("entityengine.command.mob.remove")
                        .withArguments(new StringArgument("uuid"))
                        .executes((sender, args) -> {
                            String value = args.getUnchecked("uuid");
                            try {
                                sender.sendMessage(api.mobs().remove(UUID.fromString(value))
                                        ? "Removed managed mob " + value + "." : "Managed mob not found: " + value);
                            } catch (IllegalArgumentException exception) {
                                sender.sendMessage("Invalid UUID: " + value);
                            }
                        }))
                .withSubcommand(new CommandAPICommand("list")
                        .withPermission("entityengine.command.mob.list")
                        .executes((CommandExecutor) (sender, args) -> list(sender, "Mobs", api.mobs().ids())));
    }

    private CommandAPICommand skill() {
        return new CommandAPICommand("skill")
                .withSubcommand(new CommandAPICommand("cast")
                        .withPermission("entityengine.command.skill.cast")
                        .withArguments(skillId())
                        .executesPlayer((player, args) -> {
                            String id = args.getUnchecked("skill");
                            boolean cast = api.skills().cast(id,
                                    new SkillApi.SkillContext(player, player, player.getLocation()));
                            player.sendMessage(cast ? "Cast skill " + id + "." : "Could not cast skill " + id + ".");
                        }))
                .withSubcommand(new CommandAPICommand("list")
                        .withPermission("entityengine.command.skill.list")
                        .executes((CommandExecutor) (sender, args) -> list(sender, "Skills", api.skills().ids())));
    }

    private CommandAPICommand drop() {
        return new CommandAPICommand("drop")
                .withSubcommand(new CommandAPICommand("run")
                        .withPermission("entityengine.command.drop.run")
                        .withArguments(dropId())
                        .executesPlayer((player, args) -> {
                            String id = args.getUnchecked("drop");
                            boolean dropped = api.drops().drop(id, new io.github.lijinhong11.entityengine.core.api.DropContext(
                                    player, player, player.getLocation()));
                            player.sendMessage(dropped ? "Dropped table " + id + "." : "Could not drop table " + id + ".");
                        }))
                .withSubcommand(new CommandAPICommand("list")
                        .withPermission("entityengine.command.drop.list")
                        .executes((CommandExecutor) (sender, args) -> list(sender, "DropTables", api.drops().ids())));
    }

    private CommandAPICommand spawner() {
        return new CommandAPICommand("spawner")
                .withSubcommand(new CommandAPICommand("list")
                        .withPermission("entityengine.command.spawner.list")
                        .executes((CommandExecutor) (sender, args) -> list(sender, "Spawners", api.spawners().ids())))
                .withSubcommand(new CommandAPICommand("info")
                        .withPermission("entityengine.command.spawner.info")
                        .withArguments(spawnerId())
                        .executes((CommandExecutor) (sender, args) -> spawnerInfo(sender, args.getUnchecked("spawner"))))
                .withSubcommand(spawnerAction("enable", "entityengine.command.spawner.enable", api.spawners()::enable))
                .withSubcommand(spawnerAction("disable", "entityengine.command.spawner.disable", api.spawners()::disable))
                .withSubcommand(spawnerAction("trigger", "entityengine.command.spawner.trigger", api.spawners()::trigger));
    }

    private CommandAPICommand spawnerAction(String name, String permission, java.util.function.Predicate<String> action) {
        return new CommandAPICommand(name).withPermission(permission).withArguments(spawnerId())
                .executes((sender, args) -> {
                    String id = args.getUnchecked("spawner");
                    sender.sendMessage(action.test(id) ? "Spawner " + id + " action completed: " + name + "."
                            : "Spawner action did not change anything: " + id);
                });
    }

    private void spawnerInfo(CommandSender sender, String id) {
        SpawnerDefinition definition = api.spawners().definition(id).orElse(null);
        if (definition == null) {
            sender.sendMessage("Unknown spawner: " + id);
            return;
        }
        SpawnerApi.SpawnerView state = api.spawners().active().stream()
                .filter(view -> view.id().equalsIgnoreCase(definition.id())).findFirst().orElse(null);
        sender.sendMessage("Spawner " + definition.id() + ": mob=" + definition.mobId() + ", world="
                + definition.world() + ", enabled=" + (state != null && state.active()) + ", mobs="
                + (state == null ? 0 : state.mobCount()));
    }

    private CommandAPICommand scene() {
        return new CommandAPICommand("scene")
                .withSubcommand(new CommandAPICommand("show")
                        .withPermission("entityengine.command.scene.show")
                        .withArguments(sceneId())
                        .executesPlayer((player, args) -> {
                            String id = args.getUnchecked("scene");
                            player.sendMessage(api.scenes().show(id, player)
                                    ? "Showing scene " + id + "." : "Could not show scene " + id + ".");
                        }))
                .withSubcommand(new CommandAPICommand("close")
                        .withPermission("entityengine.command.scene.close")
                        .executesPlayer((PlayerCommandExecutor) (player, args) -> closeScene(player)))
                .withSubcommand(new CommandAPICommand("list")
                        .withPermission("entityengine.command.scene.list")
                        .executes((CommandExecutor) (sender, args) -> list(sender, "Scenes", api.scenes().ids())));
    }

    private void closeScene(Player player) {
        boolean closed = false;
        for (String id : api.scenes().ids()) closed |= api.scenes().hide(id, player);
        player.sendMessage(closed ? "Closed the active scene." : "No scene is active.");
    }

    private CommandAPICommand encounter() {
        return new CommandAPICommand("encounter")
                .withSubcommand(new CommandAPICommand("list")
                        .withPermission("entityengine.command.encounter.list")
                        .executes((CommandExecutor) (sender, args) -> list(sender, "Encounters", api.encounters().ids())))
                .withSubcommand(new CommandAPICommand("active")
                        .withPermission("entityengine.command.encounter.active")
                        .executes((CommandExecutor) (sender, args) -> activeEncounters(sender)))
                .withSubcommand(new CommandAPICommand("start")
                        .withPermission("entityengine.command.encounter.start")
                        .withArguments(encounterId(), new StringArgument("mob-uuid"))
                        .executes((sender, args) -> {
                            String id = args.getUnchecked("encounter");
                            UUID mob = uuid(sender, args.getUnchecked("mob-uuid"));
                            if (mob == null) return;
                            api.encounters().start(id, mob).ifPresentOrElse(
                                    instance -> sender.sendMessage("Encounter instance: " + instance),
                                    () -> sender.sendMessage("Could not start encounter " + id + "."));
                        }))
                .withSubcommand(new CommandAPICommand("stop")
                        .withPermission("entityengine.command.encounter.stop")
                        .withArguments(new StringArgument("instance-uuid"))
                        .executes((sender, args) -> {
                            UUID instance = uuid(sender, args.getUnchecked("instance-uuid"));
                            if (instance != null) sender.sendMessage(api.encounters().stop(instance)
                                    ? "Stopped encounter " + instance + "." : "Encounter not found: " + instance);
                        }))
                .withSubcommand(new CommandAPICommand("signal")
                        .withPermission("entityengine.command.encounter.signal")
                        .withArguments(new StringArgument("instance-uuid"), new StringArgument("name"))
                        .executes((sender, args) -> {
                            UUID instance = uuid(sender, args.getUnchecked("instance-uuid"));
                            String name = args.getUnchecked("name");
                            if (instance != null) sender.sendMessage(api.encounters().signal(instance, name)
                                    ? "Signalled encounter " + instance + ": " + name
                                    : "Encounter not found: " + instance);
                        }));
    }

    private void activeEncounters(CommandSender sender) {
        Collection<EncounterApi.EncounterView> active = api.encounters().active();
        sender.sendMessage("Active encounters (" + active.size() + "):");
        for (EncounterApi.EncounterView view : active) sender.sendMessage(view.instanceId() + " "
                + view.definitionId() + " mob=" + view.mobEntityId() + " phase=" + view.phaseId()
                + " participants=" + view.participants());
    }

    private CommandAPICommand zone() {
        return new CommandAPICommand("zone")
                .withSubcommand(new CommandAPICommand("list")
                        .withPermission("entityengine.command.zone.list")
                        .executes((CommandExecutor) (sender, args) -> list(sender, "Trigger zones", api.triggerZones().ids())))
                .withSubcommand(new CommandAPICommand("active")
                        .withPermission("entityengine.command.zone.active")
                        .executes((CommandExecutor) (sender, args) -> {
                            var active = api.triggerZones().active();
                            sender.sendMessage("Active trigger zones (" + active.size() + "):");
                            for (var state : active) sender.sendMessage(state.id() + " occupants=" + state.occupants().size());
                        }))
                .withSubcommand(new CommandAPICommand("pulse")
                        .withPermission("entityengine.command.zone.pulse")
                        .withArguments(zoneId(), new EntitySelectorArgument.OnePlayer("player"))
                        .executes((sender, args) -> {
                            String id = args.getUnchecked("zone");
                            Player player = args.getUnchecked("player");
                            sender.sendMessage(api.triggerZones().pulse(id, player)
                                    ? "Pulsed trigger zone " + id + "." : "Unknown trigger zone: " + id);
                        }));
    }

    private static UUID uuid(CommandSender sender, String raw) {
        try { return UUID.fromString(raw); }
        catch (IllegalArgumentException exception) { sender.sendMessage("Invalid UUID: " + raw); return null; }
    }

    private Argument<String> mobId() { return idArgument("mob", () -> api.mobs().ids()); }
    private Argument<String> skillId() { return idArgument("skill", () -> api.skills().ids()); }
    private Argument<String> spawnerId() { return idArgument("spawner", () -> api.spawners().ids()); }
    private Argument<String> dropId() { return idArgument("drop", () -> api.drops().ids()); }
    private Argument<String> sceneId() { return idArgument("scene", () -> api.scenes().ids()); }
    private Argument<String> encounterId() { return idArgument("encounter", () -> api.encounters().ids()); }
    private Argument<String> zoneId() { return idArgument("zone", () -> api.triggerZones().ids()); }

    private static Argument<String> idArgument(String name, Supplier<Collection<String>> ids) {
        return new StringArgument(name).replaceSuggestions(ArgumentSuggestions.stringCollection(info -> ids.get()));
    }

    private static void list(CommandSender sender, String label, Collection<String> ids) {
        sender.sendMessage(label + " (" + ids.size() + "): " + (ids.isEmpty() ? "none" : String.join(", ", ids)));
    }

    private static void report(CommandSender sender, ConfigLoadResult result) {
        for (ConfigDiagnostic diagnostic : result.diagnostics()) {
            sender.sendMessage(diagnostic.severity() + " " + diagnostic.file() + formatPath(diagnostic.path())
                    + ": " + diagnostic.message());
        }
    }

    private static long errorCount(ConfigLoadResult result) {
        return result.diagnostics().stream()
                .filter(diagnostic -> diagnostic.severity() == ConfigDiagnostic.Severity.ERROR).count();
    }

    private static String formatPath(String path) { return path.isBlank() ? "" : " [" + path + "]"; }
}
