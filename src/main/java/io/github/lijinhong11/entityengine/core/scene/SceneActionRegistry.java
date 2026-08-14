package io.github.lijinhong11.entityengine.core.scene;

import io.github.lijinhong11.entityengine.core.api.SkillApi;
import io.github.lijinhong11.entityengine.core.model.SceneDefinition;
import io.github.lijinhong11.mittellib.gui.dialog.impl.input.TextInputDialog;
import io.github.lijinhong11.mittellib.item.MittelItem;
import io.github.lijinhong11.mittellib.utils.components.ComponentUtils;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Logger;

public final class SceneActionRegistry {
    @FunctionalInterface
    public interface ActionExecutor {
        void execute(ActionContext context, Runnable continuation);
    }

    @FunctionalInterface
    public interface ActionFactory {
        ActionExecutor create(SceneDefinition.SceneActionCall call);
    }

    public record ActionContext(SceneService service, SceneSession session,
                                SceneSession.EntityHandle source, Map<String, String> args) {
        public Player player() { return session.player(); }
        public String arg(String... names) {
            for (String name : names) for (Map.Entry<String, String> entry : args.entrySet())
                if (entry.getKey().equalsIgnoreCase(name)) return entry.getValue();
            return "";
        }
    }

    private final JavaPlugin plugin;
    private final SkillApi skills;
    private final Logger logger;
    private final Map<String, ActionFactory> factories = new ConcurrentHashMap<>();
    private final Map<String, ActionExecutor> executors = new ConcurrentHashMap<>();

    public SceneActionRegistry(JavaPlugin plugin, SkillApi skills) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.skills = Objects.requireNonNull(skills, "skills");
        this.logger = plugin.getLogger();
        registerBuiltins();
    }

    public void registerFactory(String name, ActionFactory factory) {
        factories.put(key(name), Objects.requireNonNull(factory, "factory"));
    }

    public void registerExecutor(String name, ActionExecutor executor) {
        executors.put(key(name), Objects.requireNonNull(executor, "executor"));
    }

    public void unregister(String name) {
        factories.remove(key(name));
        executors.remove(key(name));
    }

    void execute(SceneService service, SceneSession session, SceneSession.EntityHandle source,
                 List<SceneDefinition.SceneActionCall> calls, Runnable completion) {
        long generation = session.generation();
        executeAt(service, session, source, calls, 0, generation, completion);
    }

    private void executeAt(SceneService service, SceneSession session, SceneSession.EntityHandle source,
                           List<SceneDefinition.SceneActionCall> calls, int index, long generation, Runnable completion) {
        if (!session.valid(generation)) return;
        if (index >= calls.size()) {
            completion.run();
            return;
        }
        SceneDefinition.SceneActionCall call = calls.get(index);
        ActionExecutor executor = executors.get(key(call.name()));
        ActionFactory factory = factories.get(key(call.name()));
        if (factory != null) executor = factory.create(call);
        if (executor == null) {
            logger.warning("Unknown scene action: " + call.name());
            executeAt(service, session, source, calls, index + 1, generation, completion);
            return;
        }
        Map<String, String> args = interpolate(call.args(), session);
        Runnable next = () -> {
            if (!Bukkit.isPrimaryThread()) {
                service.dispatch(() -> executeAt(service, session, source, calls, index + 1, generation, completion));
            } else executeAt(service, session, source, calls, index + 1, generation, completion);
        };
        try {
            executor.execute(new ActionContext(service, session, source, args), next);
        } catch (RuntimeException exception) {
            logger.warning("Scene action " + call.name() + " failed: " + exception.getMessage());
            next.run();
        }
    }

    private void registerBuiltins() {
        immediate("message", context -> context.player().sendMessage(ComponentUtils.deserialize(value(context))));
        immediate("broadcast", context -> Bukkit.broadcast(ComponentUtils.deserialize(value(context))));
        immediate("actionbar", context -> context.player().sendActionBar(ComponentUtils.deserialize(value(context))));
        immediate("command", context -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), value(context)));
        immediate("playercommand", context -> context.player().performCommand(value(context)));
        immediate("title", this::title);
        immediate("sound", this::sound);
        immediate("giveitem", this::giveItem);
        immediate("teleport", SceneActionRegistry::teleport);
        immediate("particle", this::particle);
        immediate("settext", context -> context.service().setText(context.player(),
                context.arg("target", "id", "entity", "e"), context.arg("text", "value", "v")));
        immediate("close", context -> context.service().close(context.player()));
        immediate("skill", this::skill);
        registerExecutor("delay", (context, continuation) -> context.service().delay(continuation,
                Math.max(0, integer(context.arg("ticks", "t", "value"), 20))));
        registerExecutor("input", this::input);
    }

    private void immediate(String name, Consumer<ActionContext> action) {
        registerExecutor(name, (context, continuation) -> {
            action.accept(context);
            continuation.run();
        });
    }

    private void input(ActionContext context, Runnable continuation) {
        String variable = context.arg("var", "name", "placeholder");
        if (variable.isBlank()) {
            logger.warning("Scene input action requires var/name");
            continuation.run();
            return;
        }
        String title = context.arg("title");
        if (title.isBlank()) title = "Please enter:";
        String label = context.arg("label", "text", "value");
        long generation = context.session().generation();
        TextInputDialog.create(ComponentUtils.deserialize(title), ComponentUtils.deserialize(label), input -> {
            if (!context.session().valid(generation)) return;
            String bounded = input == null ? "" : input.substring(0, Math.min(256, input.length()));
            context.session().variables().put(variable, bounded);
            continuation.run();
        }).show(context.player());
    }

    private void title(ActionContext context) {
        String title = context.arg("title", "value", "v");
        String subtitle = context.arg("subtitle");
        int in = integer(context.arg("fadein", "in"), 10);
        int stay = integer(context.arg("stay"), 70);
        int out = integer(context.arg("fadeout", "out"), 10);
        context.player().showTitle(Title.title(ComponentUtils.deserialize(title), ComponentUtils.deserialize(subtitle),
                Title.Times.times(Duration.ofMillis(in * 50L), Duration.ofMillis(stay * 50L), Duration.ofMillis(out * 50L))));
    }

    private void sound(ActionContext context) {
        String sound = context.arg("sound", "s", "value", "v");
        if (sound.isBlank()) sound = "block.note_block.pling";
        context.player().playSound(context.player().getLocation(), sound,
                floating(context.arg("volume", "vol"), 1), floating(context.arg("pitch", "p"), 1));
    }

    private void giveItem(ActionContext context) {
        String raw = context.arg("item", "material", "value", "v");
        ItemStack stack = null;
        try {
            if (!raw.isBlank()) stack = new ItemStack(Material.valueOf(raw.toUpperCase(Locale.ROOT)),
                    Math.clamp(integer(context.arg("amount", "a"), 1), 1, 99));
            else if (!context.args().isEmpty()) {
                Map<String, Object> item = new HashMap<>(context.args());
                stack = MittelItem.readFromSection(ConfigSections.fromMap(item)).get();
            }
        } catch (Exception exception) {
            logger.warning("Invalid giveitem action: " + exception.getMessage());
        }
        if (stack == null) return;
        Map<Integer, ItemStack> overflow = context.player().getInventory().addItem(stack);
        overflow.values().forEach(item -> context.player().getWorld().dropItem(context.player().getLocation(), item));
    }

    private static void teleport(ActionContext context) {
        String raw = value(context);
        String[] parts = raw.trim().split("[ ,]+", -1);
        if (parts.length < 3) return;
        try {
            Location current = context.player().getLocation();
            float yaw = parts.length > 3 ? Float.parseFloat(parts[3]) : current.getYaw();
            float pitch = parts.length > 4 ? Float.parseFloat(parts[4]) : current.getPitch();
            context.player().teleport(new Location(current.getWorld(), Double.parseDouble(parts[0]),
                    Double.parseDouble(parts[1]), Double.parseDouble(parts[2]), yaw, pitch));
        } catch (NumberFormatException ignored) { }
    }

    private void particle(ActionContext context) {
        String name = context.arg("particle", "type", "value", "v");
        try {
            Particle particle = Particle.valueOf(name.toUpperCase(Locale.ROOT));
            Location location = context.source() == null ? context.player().getLocation() : context.source().location();
            context.player().spawnParticle(particle, location, Math.max(0, integer(context.arg("count", "c"), 10)));
        } catch (IllegalArgumentException exception) {
            logger.warning("Unknown particle in scene action: " + name);
        }
    }

    private void skill(ActionContext context) {
        String id = context.arg("s", "skill", "id");
        Entity target = context.player();
        String targetId = context.arg("target");
        if (!targetId.isBlank()) {
            try {
                Entity found = Bukkit.getEntity(java.util.UUID.fromString(targetId));
                if (found != null) target = found;
            } catch (IllegalArgumentException ignored) {
                SceneSession.EntityHandle packetTarget = context.session().handle(targetId);
                if (packetTarget != null) logger.fine("Packet scene entity cannot be a Bukkit skill target; using player");
            }
        }
        skills.cast(id, new SkillApi.SkillContext(context.player(), target, context.player().getLocation()));
    }

    private static Map<String, String> interpolate(Map<String, String> args, SceneSession session) {
        Map<String, String> result = new HashMap<>();
        args.forEach((key, value) -> result.put(key, interpolate(value, session)));
        return result;
    }

    private static String interpolate(String value, SceneSession session) {
        String result = value.replace("%player%", session.player().getName());
        for (Map.Entry<String, Object> variable : session.variables().entrySet()) {
            String replacement = String.valueOf(variable.getValue());
            result = result.replace("%" + variable.getKey() + "%", replacement)
                    .replace("<var." + variable.getKey() + ">", replacement);
        }
        return result;
    }

    private static String value(ActionContext context) { return context.arg("value", "v", "text", "message"); }
    private static int integer(String value, int fallback) { try { return Integer.parseInt(value); } catch (NumberFormatException exception) { return fallback; } }
    private static float floating(String value, float fallback) { try { return Float.parseFloat(value); } catch (NumberFormatException exception) { return fallback; } }
    private static String key(String name) { return Objects.requireNonNull(name, "name").toLowerCase(Locale.ROOT); }
}
