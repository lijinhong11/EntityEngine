package io.github.lijinhong11.entityengine.core.spawner;

import io.github.lijinhong11.entityengine.core.api.MobApi;
import io.github.lijinhong11.entityengine.core.api.SkillApi;
import io.github.lijinhong11.entityengine.core.api.SpawnerApi;
import io.github.lijinhong11.entityengine.core.config.ConfigSnapshot;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.mob.MobInstance;
import io.github.lijinhong11.entityengine.core.mob.MobService;
import io.github.lijinhong11.entityengine.core.model.ConditionCall;
import io.github.lijinhong11.entityengine.core.model.SpawnerDefinition;
import io.github.lijinhong11.entityengine.core.skill.ExternalContentProvider;
import io.github.lijinhong11.entityengine.core.skill.SkillReference;
import io.github.lijinhong11.entityengine.core.skill.SkillRecursionGuard;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldBorder;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.TreeSet;

/** Runs all configured spawners from one server-thread scheduler. */
public final class SpawnerService implements SpawnerApi {
    public static final long DEFAULT_TICK_INTERVAL = 20;
    private static final int SAFE_LOCATION_ATTEMPTS = 24;

    private final JavaPlugin plugin;
    private final DefinitionRegistry definitions;
    private final MobApi mobs;
    private final MobService mobService;
    private final SpawnerStateStore stateStore;
    private final SkillApi skills;
    private final long tickInterval;
    private final ExternalContentProvider external;
    private final Map<UUID, String> locallyAssociated = new LinkedHashMap<>();
    private final Set<String> warnedConditions = new LinkedHashSet<>();
    private Map<String, SpawnerInstance> instances = Map.of();
    private Map<String, SpawnerStateStore.StoredState> loadedState;
    private ConfigSnapshot installedSnapshot;
    private BukkitTask task;
    private boolean dirty;
    private boolean stopped;
    private java.util.function.BiConsumer<String, UUID> encounterStarter = (id, mob) -> { };

    public SpawnerService(JavaPlugin plugin, DefinitionRegistry definitions, MobService mobs, SkillApi skills) {
        this(plugin, definitions, mobs, new YamlSpawnerStateStore(plugin), skills, DEFAULT_TICK_INTERVAL,
                ExternalContentProvider.NONE);
    }

    public SpawnerService(JavaPlugin plugin, DefinitionRegistry definitions, MobService mobs, SkillApi skills,
                          ExternalContentProvider external) {
        this(plugin, definitions, mobs, new YamlSpawnerStateStore(plugin), skills, DEFAULT_TICK_INTERVAL, external);
    }

    public SpawnerService(JavaPlugin plugin, DefinitionRegistry definitions, MobService mobs) {
        this(plugin, definitions, mobs, new YamlSpawnerStateStore(plugin), null, DEFAULT_TICK_INTERVAL,
                ExternalContentProvider.NONE);
    }

    public SpawnerService(JavaPlugin plugin, DefinitionRegistry definitions, MobService mobs,
                          SpawnerStateStore stateStore, SkillApi skills) {
        this(plugin, definitions, (MobApi) mobs, stateStore, skills, DEFAULT_TICK_INTERVAL,
                ExternalContentProvider.NONE);
    }

    public SpawnerService(JavaPlugin plugin, DefinitionRegistry definitions, MobService mobs,
                          SpawnerStateStore stateStore, SkillApi skills, long tickInterval) {
        this(plugin, definitions, (MobApi) mobs, stateStore, skills, tickInterval, ExternalContentProvider.NONE);
    }

    /**
     * The generic MobApi constructor cannot recover persisted spawner attribution because MobView does not expose it.
     * Mobs spawned by this service are still tracked for its lifetime.
     */
    public SpawnerService(JavaPlugin plugin, DefinitionRegistry definitions, MobApi mobs,
                           SpawnerStateStore stateStore, SkillApi skills, long tickInterval) {
        this(plugin, definitions, mobs, stateStore, skills, tickInterval, ExternalContentProvider.NONE);
    }

    public SpawnerService(JavaPlugin plugin, DefinitionRegistry definitions, MobApi mobs,
                           SpawnerStateStore stateStore, SkillApi skills, long tickInterval,
                           ExternalContentProvider external) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.mobs = Objects.requireNonNull(mobs, "mobs");
        this.mobService = mobs instanceof MobService service ? service : null;
        this.stateStore = Objects.requireNonNull(stateStore, "stateStore");
        this.skills = skills;
        this.external = Objects.requireNonNull(external, "external");
        if (tickInterval < 1) throw new IllegalArgumentException("tickInterval must be positive");
        this.tickInterval = tickInterval;
        requireMainThread();
        try {
            loadedState = normalize(stateStore.load());
        } catch (IOException exception) {
            loadedState = Map.of();
            plugin.getLogger().severe("Could not load spawner state: " + exception.getMessage());
        }
        reconcile();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, tickInterval, tickInterval);
    }

    public SpawnerService(JavaPlugin plugin, DefinitionRegistry definitions, MobApi mobs,
                          SpawnerStateStore stateStore, SkillApi skills) {
        this(plugin, definitions, mobs, stateStore, skills, DEFAULT_TICK_INTERVAL);
    }

    @Override public Set<String> ids() {
        reconcileIfNeeded();
        TreeSet<String> result = new TreeSet<>();
        instances.values().forEach(instance -> result.add("ee:" + instance.definition().id()));
        external.spawnerIds().forEach(id -> result.add("mm:" + id));
        return java.util.Collections.unmodifiableSet(result);
    }
    @Override public Optional<SpawnerDefinition> definition(String id) {
        Reference reference = reference(id);
        return reference != null && reference.local() ? definitions.snapshot().spawner(reference.id()) : Optional.empty();
    }
    @Override public boolean exists(String id) { return reference(id) != null; }

    @Override
    public Collection<SpawnerView> active() {
        reconcileIfNeeded();
        ArrayList<SpawnerView> result = new ArrayList<>();
        instances.values().forEach(instance -> result.add(new SpawnerView("ee:" + instance.definition().id(),
                instance.enabled(), instance.activeMobIds().size())));
        return List.copyOf(result);
    }

    @Override public boolean start(String id) { return action(id, ExternalContentProvider.SpawnerAction.ENABLE); }
    @Override public boolean stop(String id) { return action(id, ExternalContentProvider.SpawnerAction.DISABLE); }

    @Override
    public boolean trigger(String id) {
        requireMainThread();
        Reference reference = reference(id);
        if (reference == null) return false;
        if (!reference.local()) return externalAction(reference.id(), ExternalContentProvider.SpawnerAction.TRIGGER);
        reconcileIfNeeded();
        SpawnerInstance instance = instances.get(key(reference.id()));
        if (instance == null || stopped) return false;
        refreshMembership();
        boolean spawned = spawn(instance, Bukkit.getCurrentTick());
        persistIfDirty();
        return spawned;
    }

    public Optional<SpawnerInstance> instance(String id) {
        reconcileIfNeeded();
        return Optional.ofNullable(instances.get(key(id)));
    }

    public void reconcile() {
        requireMainThread();
        ConfigSnapshot snapshot = definitions.snapshot();
        long tick = Bukkit.getCurrentTick();
        long now = System.currentTimeMillis();
        Map<String, SpawnerInstance> replacement = new LinkedHashMap<>();
        for (Map.Entry<String, SpawnerDefinition> entry : snapshot.spawners().entrySet()) {
            SpawnerInstance current = instances.get(entry.getKey());
            if (current != null) {
                current.definition(entry.getValue());
                replacement.put(entry.getKey(), current);
                continue;
            }
            SpawnerStateStore.StoredState stored = loadedState.get(entry.getKey());
            boolean enabled = stored == null || stored.enabled();
            long next = stored == null ? 0 : tickFromEpoch(tick, now, stored.nextAttemptEpochMillis());
            long warmup = stored == null ? 0 : tickFromEpoch(tick, now, stored.warmupUntilEpochMillis());
            replacement.put(entry.getKey(), new SpawnerInstance(entry.getValue(), enabled, next, warmup));
        }
        instances = Map.copyOf(replacement);
        installedSnapshot = snapshot;
        loadedState = Map.of();
        locallyAssociated.entrySet().removeIf(entry -> !instances.containsKey(entry.getValue()));
        refreshMembership();
    }

    public void shutdown() {
        requireMainThread();
        if (stopped) return;
        stopped = true;
        if (task != null) task.cancel();
        task = null;
        dirty = true;
        persistIfDirty();
    }

    public void encounterStarter(java.util.function.BiConsumer<String, UUID> starter) {
        encounterStarter = Objects.requireNonNull(starter, "starter");
    }

    public void reconcileEncounters() {
        requireMainThread();
        if (stopped || mobService == null) return;
        reconcileIfNeeded();
        refreshMembership();
        for (SpawnerInstance instance : instances.values()) {
            String encounterId = instance.definition().encounterId();
            if (encounterId == null) continue;
            for (UUID mobId : Set.copyOf(instance.mutableActiveMobIds())) {
                if (mobService.instance(mobId).filter(MobInstance::active).isPresent()) {
                    encounterStarter.accept(encounterId, mobId);
                }
            }
        }
    }

    private void tick() {
        if (stopped) return;
        reconcileIfNeeded();
        refreshMembership();
        long tick = Bukkit.getCurrentTick();
        for (SpawnerInstance instance : instances.values()) process(instance, tick);
        persistIfDirty();
    }

    private void process(SpawnerInstance instance, long tick) {
        if (!instance.enabled()) {
            clearWarmup(instance);
            return;
        }
        SpawnerDefinition definition = instance.definition();
        World world = Bukkit.getWorld(definition.world());
        if (world == null) {
            clearWarmup(instance);
            return;
        }
        Location origin = origin(definition, world);
        leash(instance, origin);
        if (!hasActivatingPlayer(origin, definition.activationRange()) || atCapacity(instance)) {
            clearWarmup(instance);
            return;
        }
        if (tick < instance.nextAttemptTick() || !conditionsPass(instance, origin, world)) {
            clearWarmup(instance);
            return;
        }
        if (definition.warmupTicks() > 0) {
            if (instance.warmupUntilTick() == 0) {
                instance.warmupUntilTick(tick + definition.warmupTicks());
                dirty = true;
                return;
            }
            if (tick < instance.warmupUntilTick()) return;
        }
        spawn(instance, tick);
    }

    private boolean spawn(SpawnerInstance instance, long tick) {
        SpawnerDefinition definition = instance.definition();
        World world = Bukkit.getWorld(definition.world());
        if (world == null || atCapacity(instance)) return false;
        int capacity = definition.maxMobs() == 0 ? definition.amount()
                : Math.min(definition.amount(), definition.maxMobs() - instance.mutableActiveMobIds().size());
        int spawned = 0;
        for (int i = 0; i < capacity; i++) {
            Location location = safeLocation(definition, world).orElse(null);
            if (location == null) break;
            Optional<MobApi.MobView> view;
            if (mobService != null && mobService.definition(definition.mobId()).isPresent()) {
                view = mobService.spawn(definition.mobId(), location, CreatureSpawnEvent.SpawnReason.SPAWNER,
                        definition.id()).map(mob -> new MobApi.MobView(mob.entity().getUniqueId(),
                        "ee:" + mob.definition().id(), mob.entity()));
            } else {
                view = mobs.spawn(definition.mobId(), location);
            }
            if (view.isEmpty()) continue;
            MobApi.MobView mob = view.get();
            instance.mutableActiveMobIds().add(mob.id());
            locallyAssociated.put(mob.id(), key(definition.id()));
            spawned++;
            runOnSpawnSkills(definition, mob.entity(), location);
            if (definition.encounterId() != null && mobService != null
                    && mobService.instance(mob.id()).isPresent()) {
                encounterStarter.accept(definition.encounterId(), mob.id());
            }
        }
        instance.warmupUntilTick(0);
        instance.nextAttemptTick(tick + definition.cooldownTicks());
        dirty = true;
        return spawned > 0;
    }

    private void runOnSpawnSkills(SpawnerDefinition definition, LivingEntity mob, Location origin) {
        if (skills == null) return;
        SkillApi.SkillContext context = new SkillApi.SkillContext(mob, mob, origin);
        for (String skill : definition.onSpawnSkills()) {
            try {
                skills.cast(skill, context);
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Spawner " + definition.id() + " could not cast " + skill + ": "
                        + exception.getMessage());
            }
        }
    }

    private void refreshMembership() {
        instances.values().forEach(instance -> instance.mutableActiveMobIds().clear());
        locallyAssociated.entrySet().removeIf(entry -> mobs.mob(entry.getKey()).filter(this::valid).isEmpty());
        locallyAssociated.forEach((uuid, id) -> {
            SpawnerInstance instance = instances.get(id);
            if (instance != null) instance.mutableActiveMobIds().add(uuid);
        });
        if (mobService == null) return;
        for (World world : Bukkit.getWorlds()) for (LivingEntity entity : world.getLivingEntities()) {
            MobInstance mob = mobService.instance(entity.getUniqueId()).orElse(null);
            if (mob == null || !mob.active() || !entity.isValid() || entity.isDead()) continue;
            String id = mob.spawnerId().map(SpawnerService::key).orElse(null);
            SpawnerInstance instance = id == null ? null : instances.get(id);
            if (instance != null) {
                instance.mutableActiveMobIds().add(entity.getUniqueId());
                locallyAssociated.put(entity.getUniqueId(), id);
            }
        }
    }

    private boolean valid(MobApi.MobView view) {
        return view.entity().isValid() && !view.entity().isDead();
    }

    private void leash(SpawnerInstance instance, Location origin) {
        double range = instance.definition().leashRange();
        if (range <= 0) return;
        double rangeSquared = range * range;
        for (UUID id : Set.copyOf(instance.mutableActiveMobIds())) {
            LivingEntity entity = mobs.mob(id).map(MobApi.MobView::entity).orElse(null);
            if (entity == null) continue;
            if (entity.getWorld().equals(origin.getWorld())
                    && entity.getLocation().distanceSquared(origin) <= rangeSquared) continue;
            safeLocation(instance.definition(), origin.getWorld()).ifPresent(entity::teleport);
        }
    }

    private boolean conditionsPass(SpawnerInstance instance, Location origin, World world) {
        for (ConditionCall call : instance.definition().conditions()) {
            boolean result = switch (call.name()) {
                case "playersinradius" -> countInRange(origin, Player.class, radius(call, instance.definition().activationRange()),
                        call.args());
                case "mobcount" -> countMatches(instance.mutableActiveMobIds().size(), call.args());
                case "time" -> timeMatches(world.getTime(), call.args());
                case "chance" -> ThreadLocalRandom.current().nextDouble() < chance(call.args());
                case "inworld" -> world.getName().equalsIgnoreCase(argument(call.args(), "world", "name", ""));
                default -> unsupportedCondition(call.name());
            };
            if (call.negated() ? result : !result) return false;
        }
        return true;
    }

    private boolean unsupportedCondition(String name) {
        if (warnedConditions.add(name)) plugin.getLogger().warning("Unsupported spawner condition: " + name);
        return false;
    }

    private static boolean countInRange(Location origin, Class<? extends Player> type, double radius,
                                        Map<String, String> args) {
        int count = 0;
        double squared = radius * radius;
        for (Player player : origin.getWorld().getPlayers()) {
            if (type.isInstance(player) && player.isValid() && !player.isDead()
                    && player.getLocation().distanceSquared(origin) <= squared) count++;
        }
        return countMatches(count, args);
    }

    private static boolean countMatches(int count, Map<String, String> args) {
        int min = integer(args, "min", integer(args, "amount", 1));
        int max = integer(args, "max", Integer.MAX_VALUE);
        return count >= min && count <= max;
    }

    private static boolean timeMatches(long time, Map<String, String> args) {
        long min = integer(args, "min", integer(args, "from", 0));
        long max = integer(args, "max", integer(args, "to", 23999));
        time %= 24000;
        return min <= max ? time >= min && time <= max : time >= min || time <= max;
    }

    private static double chance(Map<String, String> args) {
        double value = number(args, "chance", number(args, "value", 1));
        if (value > 1) value /= 100.0;
        return Math.max(0, Math.min(1, value));
    }

    private static double radius(ConditionCall call, double fallback) {
        return Math.max(0, number(call.args(), "r", number(call.args(), "radius", fallback)));
    }

    private Optional<Location> safeLocation(SpawnerDefinition definition, World world) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double radius = definition.radius();
        int vertical = Math.max(1, (int) Math.ceil(radius));
        int baseY = (int) Math.floor(definition.y());
        for (int attempt = 0; attempt < SAFE_LOCATION_ATTEMPTS; attempt++) {
            double angle = random.nextDouble(Math.PI * 2);
            double distance = radius == 0 ? 0 : Math.sqrt(random.nextDouble()) * radius;
            double x = definition.x() + Math.cos(angle) * distance;
            double z = definition.z() + Math.sin(angle) * distance;
            int blockX = (int) Math.floor(x);
            int blockZ = (int) Math.floor(z);
            if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)) continue;
            for (int offset = 0; offset <= vertical; offset++) {
                int[] candidates = offset == 0 ? new int[]{baseY} : new int[]{baseY + offset, baseY - offset};
                for (int feetY : candidates) {
                    if (feetY <= world.getMinHeight() || feetY + 1 >= world.getMaxHeight()) continue;
                    Location result = new Location(world, x, feetY, z, definition.yaw(), definition.pitch());
                    Block floor = world.getBlockAt(blockX, feetY - 1, blockZ);
                    Block body = world.getBlockAt(blockX, feetY, blockZ);
                    Block head = world.getBlockAt(blockX, feetY + 1, blockZ);
                    if (floor.getType().isSolid() && body.isPassable() && head.isPassable()
                            && insideBorder(world.getWorldBorder(), result)) return Optional.of(result);
                }
            }
        }
        return Optional.empty();
    }

    private static boolean insideBorder(WorldBorder border, Location location) {
        return border.isInside(location);
    }

    private static boolean hasActivatingPlayer(Location origin, double range) {
        if (range <= 0) return true;
        double squared = range * range;
        for (Player player : origin.getWorld().getPlayers()) {
            if (player.isValid() && !player.isDead() && player.getGameMode() != GameMode.SPECTATOR
                    && player.getLocation().distanceSquared(origin) <= squared) return true;
        }
        return false;
    }

    private static Location origin(SpawnerDefinition definition, World world) {
        return new Location(world, definition.x(), definition.y(), definition.z(), definition.yaw(), definition.pitch());
    }

    private static boolean atCapacity(SpawnerInstance instance) {
        int max = instance.definition().maxMobs();
        return max > 0 && instance.mutableActiveMobIds().size() >= max;
    }

    private void clearWarmup(SpawnerInstance instance) {
        if (instance.warmupUntilTick() != 0) {
            instance.warmupUntilTick(0);
            dirty = true;
        }
    }

    private boolean setEnabled(String id, boolean enabled) {
        requireMainThread();
        reconcileIfNeeded();
        SpawnerInstance instance = instances.get(key(id));
        if (instance == null || instance.enabled() == enabled) return false;
        instance.enabled(enabled);
        if (!enabled) instance.warmupUntilTick(0);
        dirty = true;
        return true;
    }

    private boolean action(String id, ExternalContentProvider.SpawnerAction action) {
        requireMainThread();
        Reference reference = reference(id);
        if (reference == null) return false;
        if (!reference.local()) return externalAction(reference.id(), action);
        return setEnabled(reference.id(), action == ExternalContentProvider.SpawnerAction.ENABLE);
    }

    private Reference reference(String raw) {
        SkillReference parsed;
        try { parsed = SkillReference.parse(raw); }
        catch (IllegalArgumentException exception) { return null; }
        boolean local = definitions.snapshot().spawner(parsed.id()).isPresent();
        return switch (parsed.namespace()) {
            case LOCAL -> local ? new Reference(true, parsed.id()) : null;
            case MYTHIC -> external.spawnerExists(parsed.id()) ? new Reference(false, parsed.id()) : null;
            case UNQUALIFIED -> local ? new Reference(true, parsed.id())
                    : external.spawnerExists(parsed.id()) ? new Reference(false, parsed.id()) : null;
        };
    }

    private record Reference(boolean local, String id) { }

    private boolean externalAction(String id, ExternalContentProvider.SpawnerAction action) {
        if (!SkillRecursionGuard.enter()) return false;
        try { return external.spawnerAction(id, action); }
        finally { SkillRecursionGuard.exit(); }
    }

    private void reconcileIfNeeded() {
        if (installedSnapshot != definitions.snapshot()) reconcile();
    }

    private void persistIfDirty() {
        if (!dirty) return;
        long tick = Bukkit.getCurrentTick();
        long now = System.currentTimeMillis();
        Map<String, SpawnerStateStore.StoredState> states = new LinkedHashMap<>();
        instances.forEach((id, instance) -> states.put(id, new SpawnerStateStore.StoredState(instance.enabled(),
                epochFromTick(tick, now, instance.nextAttemptTick()),
                epochFromTick(tick, now, instance.warmupUntilTick()))));
        try {
            stateStore.save(Map.copyOf(states));
            dirty = false;
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save spawner state: " + exception.getMessage());
        }
    }

    private static long tickFromEpoch(long tick, long now, long epoch) {
        if (epoch <= now) return 0;
        return tick + Math.max(1, (epoch - now + 49) / 50);
    }

    private static long epochFromTick(long tick, long now, long target) {
        return target <= tick ? 0 : now + (target - tick) * 50;
    }

    private static Map<String, SpawnerStateStore.StoredState> normalize(
            Map<String, SpawnerStateStore.StoredState> states) {
        Map<String, SpawnerStateStore.StoredState> result = new LinkedHashMap<>();
        states.forEach((id, state) -> result.put(key(id), state));
        return Map.copyOf(result);
    }

    private static String argument(Map<String, String> args, String first, String second, String fallback) {
        return args.getOrDefault(first, args.getOrDefault(second, fallback));
    }

    private static int integer(Map<String, String> args, String name, int fallback) {
        try { return Integer.parseInt(args.getOrDefault(name, Integer.toString(fallback))); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static double number(Map<String, String> args, String name, double fallback) {
        try { return Double.parseDouble(args.getOrDefault(name, Double.toString(fallback))); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static String key(String id) {
        return Objects.requireNonNull(id, "id").toLowerCase(Locale.ROOT);
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("SpawnerService must run on the server thread");
    }
}
