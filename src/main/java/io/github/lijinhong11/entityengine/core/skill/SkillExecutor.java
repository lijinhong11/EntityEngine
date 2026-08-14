package io.github.lijinhong11.entityengine.core.skill;

import io.github.lijinhong11.entityengine.core.api.SkillApi;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.model.ConditionCall;
import io.github.lijinhong11.entityengine.core.model.SkillDefinition;
import io.github.lijinhong11.entityengine.core.model.SkillEntry;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/** Main-thread, non-blocking skill interpreter. */
public final class SkillExecutor implements SkillApi {
    public static final int MAX_DEPTH = 16;
    public static final int DEFAULT_BUDGET = 1000;

    private final DefinitionRegistry definitions;
    private final JavaPlugin plugin;
    private final MechanicRegistry mechanics;
    private final TargeterRegistry targeters;
    private final ConditionRegistry conditions;
    private final ExternalSkillProvider external;
    private final SkillResolver resolver;
    private final Map<CooldownKey, Long> cooldowns = new ConcurrentHashMap<>();
    private final Set<Handle> active = ConcurrentHashMap.newKeySet();
    private volatile boolean stopped;

    public SkillExecutor(DefinitionRegistry definitions, JavaPlugin plugin, MechanicRegistry mechanics,
                          TargeterRegistry targeters, ConditionRegistry conditions) {
        this(definitions, plugin, mechanics, targeters, conditions, ExternalSkillProvider.NONE);
    }

    public SkillExecutor(DefinitionRegistry definitions, JavaPlugin plugin, MechanicRegistry mechanics,
                          TargeterRegistry targeters, ConditionRegistry conditions, ExternalSkillProvider external) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.mechanics = Objects.requireNonNull(mechanics, "mechanics");
        this.targeters = Objects.requireNonNull(targeters, "targeters");
        this.conditions = Objects.requireNonNull(conditions, "conditions");
        this.external = Objects.requireNonNull(external, "external");
        this.resolver = new SkillResolver(external);
    }

    @Override public Set<String> ids() {
        java.util.TreeSet<String> result = new java.util.TreeSet<>();
        definitions.snapshot().skills().values().forEach(skill -> result.add("ee:" + skill.id()));
        external.ids().forEach(id -> result.add("mm:" + id));
        return java.util.Collections.unmodifiableSet(result);
    }
    @Override public Optional<SkillDefinition> definition(String id) {
        SkillReference reference;
        try { reference = SkillReference.parse(id); }
        catch (IllegalArgumentException exception) { return Optional.empty(); }
        return reference.namespace() == SkillReference.Namespace.MYTHIC
                ? Optional.empty() : definitions.snapshot().skill(reference.id());
    }
    @Override public boolean exists(String id) { return resolver.exists(id, definitions.snapshot()); }

    @Override
    public boolean cast(String id, SkillApi.SkillContext context) {
        Objects.requireNonNull(context, "context");
        return cast(new SkillInvocation(id, context.caster(), context.trigger(), context.target(),
                context.origin() == null ? context.caster().getLocation() : context.origin(), context.variables())).isPresent();
    }

    /** Starts a cast and returns its execution handle when accepted. */
    public Optional<SkillExecutionHandle> cast(SkillInvocation invocation) {
        Objects.requireNonNull(invocation, "invocation");
        if (stopped) return Optional.empty();
        int bridgeDepth = ((Number) invocation.variables().getOrDefault("__entityengine_bridge_depth", 0)).intValue();
        if (bridgeDepth >= MAX_DEPTH) return Optional.empty();
        SkillResolver.Resolution resolution = resolver.resolve(invocation.skillId(), definitions.snapshot());
        if (resolution == SkillResolver.Resolution.MISSING) return Optional.empty();
        if (!resolution.local()) {
            Map<String, Object> variables = new java.util.HashMap<>(invocation.variables());
            variables.put("__entityengine_bridge_depth", bridgeDepth + 1);
            invocation = new SkillInvocation(invocation.skillId(), invocation.caster(), invocation.trigger(), invocation.initialTarget(), invocation.origin(), variables);
            if (!SkillRecursionGuard.enter()) return Optional.empty();
            try {
                return external.cast(new SkillInvocation(resolution.id(), invocation.caster(), invocation.trigger(),
                        invocation.initialTarget(), invocation.origin(), invocation.variables()))
                        ? Optional.of(completed(invocation, SkillResult.SUCCESS)) : Optional.empty();
            } finally {
                SkillRecursionGuard.exit();
            }
        }
        invocation = new SkillInvocation(resolution.id(), invocation.caster(), invocation.trigger(), invocation.initialTarget(), invocation.origin(), invocation.variables());
        Handle handle = new Handle(new io.github.lijinhong11.entityengine.core.skill.SkillContext(invocation, DEFAULT_BUDGET));
        active.add(handle);
        Runnable start = () -> executeRoot(handle);
        if (Bukkit.isPrimaryThread()) start.run();
        else handle.task = plugin.getServer().getScheduler().runTask(plugin, start);
        return Optional.of(handle);
    }

    private SkillExecutionHandle completed(SkillInvocation invocation, SkillResult result) {
        Handle handle = new Handle(new io.github.lijinhong11.entityengine.core.skill.SkillContext(invocation, DEFAULT_BUDGET));
        handle.finish(result);
        return handle;
    }

    /** Cancels pending and running executions. */
    public void shutdown() {
        stopped = true;
        for (Handle handle : List.copyOf(active)) handle.cancel();
        cooldowns.clear();
    }

    SkillResult castNested(String id, io.github.lijinhong11.entityengine.core.skill.SkillContext parent) {
        if (parent.depth() >= MAX_DEPTH || !parent.consumeBudget()) return SkillResult.ERROR;
        SkillResolver.Resolution resolution = resolver.resolve(id, definitions.snapshot());
        if (resolution == SkillResolver.Resolution.MISSING) return SkillResult.ERROR;
        if (!resolution.local()) {
            SkillInvocation invocation = new SkillInvocation(resolution.id(), parent.caster(), parent.trigger(), parent.target(),
                    parent.origin(), bridgedVariables(parent.variables()));
            if (!SkillRecursionGuard.enter()) return SkillResult.ERROR;
            try { return external.cast(invocation) ? SkillResult.SUCCESS : SkillResult.ERROR; }
            finally { SkillRecursionGuard.exit(); }
        }
        SkillDefinition definition = definition(resolution.id()).orElse(null);
        if (definition == null) return SkillResult.ERROR;
        CooldownKey key = new CooldownKey(definition.id().toLowerCase(Locale.ROOT), parent.caster().getUniqueId());
        long now = System.nanoTime();
        if (cooldowns.getOrDefault(key, 0L) > now) return SkillResult.COOLDOWN;
        if (!test(definition.conditions(), parent)) return SkillResult.CONDITION_FAILED;
        if (definition.cooldownTicks() > 0) cooldowns.put(key, now + definition.cooldownTicks() * 50_000_000L);
        Handle nested = new Handle(parent.nested());
        nested.status = SkillExecutionHandle.Status.RUNNING;
        active.add(nested);
        runDefinition(nested, definition, nested.context, 0, nested::finish);
        return nested.result == null ? SkillResult.SUCCESS : nested.result;
    }

    private static Map<String, Object> bridgedVariables(Map<String, Object> variables) {
        Map<String, Object> result = new java.util.HashMap<>(variables);
        int depth = ((Number) result.getOrDefault("__entityengine_bridge_depth", 0)).intValue();
        result.put("__entityengine_bridge_depth", depth + 1);
        return result;
    }

    private void executeRoot(Handle handle) {
        if (handle.context.cancelled() || stopped) { handle.finish(SkillResult.CANCELLED); return; }
        handle.status = SkillExecutionHandle.Status.RUNNING;
        SkillDefinition definition = definition(handle.context.invocation().skillId()).orElse(null);
        if (definition == null) { handle.finish(SkillResult.ERROR); return; }
        CooldownKey key = new CooldownKey(definition.id().toLowerCase(Locale.ROOT), handle.context.caster().getUniqueId());
        long now = System.nanoTime();
        if (cooldowns.getOrDefault(key, 0L) > now) { handle.finish(SkillResult.COOLDOWN); return; }
        try {
            if (!test(definition.conditions(), handle.context)) { handle.finish(SkillResult.CONDITION_FAILED); return; }
            if (definition.cooldownTicks() > 0) cooldowns.put(key, now + definition.cooldownTicks() * 50_000_000L);
            runDefinition(handle, definition, handle.context, 0, handle::finish);
        } catch (RuntimeException exception) {
            fail(handle, exception);
        }
    }

    private void runDefinition(Handle handle, SkillDefinition definition,
                               io.github.lijinhong11.entityengine.core.skill.SkillContext context, int index,
                               java.util.function.Consumer<SkillResult> completion) {
        if (context.cancelled() || stopped) { completion.accept(SkillResult.CANCELLED); return; }
        if (index >= definition.entries().size()) { completion.accept(SkillResult.SUCCESS); return; }
        SkillEntry entry = definition.entries().get(index);
        Runnable execute = () -> {
            try {
                if (!context.consumeBudget()) { completion.accept(context.cancelled() ? SkillResult.CANCELLED : SkillResult.ERROR); return; }
                TargetSelection selected = targeters.compile(entry.targeter()).select(context);
                if (selected.isEmpty()) { completion.accept(SkillResult.NO_TARGET); return; }
                context.setTargets(selected.entities(), selected.locations());
                if (!test(entry.conditions(), context) || ThreadLocalRandom.current().nextDouble() >= entry.chance()) {
                    runDefinition(handle, definition, context, index + 1, completion);
                    return;
                }
                SkillResult result = mechanics.compile(entry.mechanic()).execute(context);
                if (result == SkillResult.SUCCESS) runDefinition(handle, definition, context, index + 1, completion);
                else completion.accept(result);
            } catch (RuntimeException exception) {
                fail(handle, exception);
                completion.accept(SkillResult.ERROR);
            }
        };
        if (entry.delayTicks() == 0) execute.run();
        else {
            handle.status = SkillExecutionHandle.Status.SCHEDULED;
            handle.task = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                handle.status = SkillExecutionHandle.Status.RUNNING;
                execute.run();
            }, entry.delayTicks());
        }
    }

    private boolean test(List<ConditionCall> calls, io.github.lijinhong11.entityengine.core.skill.SkillContext context) {
        for (ConditionCall call : calls) {
            if (!context.consumeBudget() || !conditions.compile(call).test(context)) return false;
        }
        return true;
    }

    private void fail(Handle handle, RuntimeException exception) {
        if (!handle.logged) {
            handle.logged = true;
            plugin.getLogger().log(Level.SEVERE, "Skill execution " + handle.id + " failed", exception);
        }
        handle.finish(SkillResult.ERROR);
    }

    private record CooldownKey(String skillId, UUID casterId) { }

    private final class Handle implements SkillExecutionHandle {
        private final UUID id = UUID.randomUUID();
        private final io.github.lijinhong11.entityengine.core.skill.SkillContext context;
        private volatile Status status = Status.SCHEDULED;
        private volatile SkillResult result;
        private volatile BukkitTask task;
        private boolean logged;

        private Handle(io.github.lijinhong11.entityengine.core.skill.SkillContext context) { this.context = context; }
        @Override public UUID id() { return id; }
        @Override public Status status() { return status; }
        @Override public Optional<SkillResult> result() { return Optional.ofNullable(result); }
        @Override public boolean cancel() {
            if (result != null) return false;
            context.cancel();
            BukkitTask current = task;
            if (current != null) current.cancel();
            finish(SkillResult.CANCELLED);
            return true;
        }
        private void finish(SkillResult value) {
            if (result != null) return;
            result = value;
            status = value == SkillResult.CANCELLED ? Status.CANCELLED : Status.COMPLETED;
            active.remove(this);
        }
    }
}
