package io.github.lijinhong11.entityengine.core.encounter;

import io.github.lijinhong11.entityengine.core.api.EncounterApi;
import io.github.lijinhong11.entityengine.core.config.DefinitionRegistry;
import io.github.lijinhong11.entityengine.core.model.EncounterDefinition;
import io.github.lijinhong11.entityengine.core.mob.MobInstance;
import io.github.lijinhong11.entityengine.core.mob.MobService;
import io.github.lijinhong11.entityengine.core.scene.SceneService;
import io.github.lijinhong11.entityengine.core.skill.SkillExecutionHandle;
import io.github.lijinhong11.entityengine.core.skill.SkillExecutor;
import io.github.lijinhong11.entityengine.core.skill.SkillInvocation;
import io.github.lijinhong11.entityengine.core.skill.SkillReference;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** Owns all encounter state and advances it from one five-tick server-thread task. */
public final class EncounterService implements EncounterApi {
    private final DefinitionRegistry definitions;
    private final MobService mobs;
    private final SkillExecutor skills;
    private final SceneService scenes;
    private final Map<UUID, EncounterSession> sessions = new LinkedHashMap<>();
    private final Map<UUID, UUID> byMob = new LinkedHashMap<>();
    private final BukkitTask task;
    private boolean stopped;

    public EncounterService(JavaPlugin plugin, DefinitionRegistry definitions, MobService mobs,
                            SkillExecutor skills, SceneService scenes) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.mobs = Objects.requireNonNull(mobs, "mobs");
        this.skills = Objects.requireNonNull(skills, "skills");
        this.scenes = Objects.requireNonNull(scenes, "scenes");
        requireMainThread();
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::tick, 5L, 5L);
    }

    @Override public Set<String> ids() { return java.util.Collections.unmodifiableSet(new TreeSet<>(definitions.snapshot().encounterIds())); }
    @Override public Optional<EncounterDefinition> definition(String id) { return definitions.snapshot().encounter(id); }

    @Override
    public Collection<EncounterView> active() {
        return sessions.values().stream().map(this::view).toList();
    }

    @Override
    public Optional<UUID> start(String encounterId, UUID mobEntityId) {
        requireMainThread();
        Objects.requireNonNull(mobEntityId, "mobEntityId");
        UUID existing = byMob.get(mobEntityId);
        if (existing != null) return Optional.of(existing);
        if (stopped) return Optional.empty();
        EncounterDefinition definition = definition(encounterId).orElse(null);
        MobInstance mob = mobs.instance(mobEntityId).orElse(null);
        if (definition == null || mob == null || !mob.active()
                || !mob.definition().id().equalsIgnoreCase(localId(definition.mobId()))) return Optional.empty();
        EncounterSession session = new EncounterSession(UUID.randomUUID(), definition, mob, Bukkit.getCurrentTick());
        sessions.put(session.id, session);
        byMob.put(mobEntityId, session.id);
        if (!castEntrySkills(session)) return Optional.empty();
        updateMembership(session);
        if (!tracked(session)) return Optional.empty();
        showMissingScenes(session);
        if (!tracked(session)) return Optional.empty();
        updateHud(session);
        return tracked(session) ? Optional.of(session.id) : Optional.empty();
    }

    @Override
    public boolean stop(UUID instanceId) {
        requireMainThread();
        EncounterSession session = sessions.remove(instanceId);
        if (session == null) return false;
        byMob.remove(session.mob.entity().getUniqueId(), session.id);
        cleanup(session);
        return true;
    }

    @Override
    public boolean signal(UUID instanceId, String name) {
        requireMainThread();
        EncounterSession session = sessions.get(instanceId);
        if (session == null || name == null || name.isBlank()) return false;
        session.signals.add(name.trim().toLowerCase(Locale.ROOT));
        return true;
    }

    public boolean signalByMob(UUID mobEntityId, String name) {
        UUID instance = byMob.get(mobEntityId);
        return instance != null && signal(instance, name);
    }

    public boolean stopByMob(UUID mobEntityId) {
        UUID instance = byMob.get(mobEntityId);
        return instance != null && stop(instance);
    }

    @Override
    public Optional<EncounterView> byMob(UUID mobEntityId) {
        UUID id = byMob.get(mobEntityId);
        return Optional.ofNullable(id == null ? null : sessions.get(id)).map(this::view);
    }

    public void stopAll() {
        requireMainThread();
        for (UUID id : List.copyOf(sessions.keySet())) stop(id);
    }

    public void shutdown() {
        requireMainThread();
        if (stopped) return;
        stopped = true;
        task.cancel();
        stopAll();
    }

    private void tick() {
        for (EncounterSession session : new ArrayList<>(sessions.values())) {
            LivingEntity entity = session.mob.entity();
            if (!session.mob.active() || !entity.isValid() || entity.isDead()
                    || mobs.instance(entity.getUniqueId()).filter(value -> value == session.mob).isEmpty()) {
                stop(session.id);
                continue;
            }
            updateMembership(session);
            showMissingScenes(session);
            updateHud(session);
            if (session.phaseIndex + 1 < session.definition.phases().size() && matches(session)) transition(session);
        }
    }

    private void updateMembership(EncounterSession session) {
        LivingEntity mob = session.mob.entity();
        double leaveSquared = session.definition.leaveRadius() * session.definition.leaveRadius();
        for (UUID id : Set.copyOf(session.participants.keySet())) {
            Player player = Bukkit.getPlayer(id);
            if (!eligible(player) || player.getWorld() != mob.getWorld()
                    || player.getLocation().distanceSquared(mob.getLocation()) > leaveSquared) {
                if (player != null) scenes.closeOwned(player, session.id);
                session.participants.remove(id);
            }
        }
        double joinSquared = session.definition.joinRadius() * session.definition.joinRadius();
        for (Player player : mob.getWorld().getPlayers()) {
            if (session.participants.containsKey(player.getUniqueId()) || !eligible(player)
                    || player.getLocation().distanceSquared(mob.getLocation()) > joinSquared) continue;
            session.participants.put(player.getUniqueId(), new EncounterSession.Participant());
        }
    }

    private void showMissingScenes(EncounterSession session) {
        boolean replace = session.definition.sceneConflict() == EncounterDefinition.SceneConflict.REPLACE;
        for (Map.Entry<UUID, EncounterSession.Participant> entry : session.participants.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || scenes.isOwned(player, session.id)) continue;
            EncounterSession.Participant participant = entry.getValue();
            if (replace && participant.replaceAttempted) continue;
            boolean shown = scenes.showOwned(session.phase().sceneId(), player, session.id,
                    variables(session, player), replace);
            if (replace && shown) participant.replaceAttempted = true;
        }
    }

    private void updateHud(EncounterSession session) {
        LivingEntity mob = session.mob.entity();
        AttributeInstance attribute = mob.getAttribute(Attribute.MAX_HEALTH);
        double max = attribute == null ? 0 : attribute.getValue();
        double percent = max <= 0 ? 0 : mob.getHealth() / max * 100;
        String title = session.definition.id();
        String phase = "Phase " + (session.phaseIndex + 1) + "/" + session.definition.phases().size()
                + ": " + session.phase().id();
        String boss = String.format(Locale.ROOT, "%s: %.1f / %.1f (%.0f%%)",
                session.mob.definition().display(), mob.getHealth(), max, percent);
        for (UUID id : session.participants.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player == null) continue;
            scenes.setTextOwned(player, session.id, "EncounterTitle", title);
            scenes.setTextOwned(player, session.id, "PhaseStatus", phase);
            scenes.setTextOwned(player, session.id, "BossStatus", boss);
        }
    }

    private boolean matches(EncounterSession session) {
        long elapsed = Bukkit.getCurrentTick() - session.phaseEnteredTick;
        LivingEntity mob = session.mob.entity();
        AttributeInstance attribute = mob.getAttribute(Attribute.MAX_HEALTH);
        double max = attribute == null ? 0 : attribute.getValue();
        double percent = max <= 0 ? 0 : mob.getHealth() / max * 100;
        for (EncounterDefinition.Criterion criterion : session.phase().nextAny()) {
            if (criterion instanceof EncounterDefinition.HealthPercentAtMost health && percent <= health.percent()) return true;
            if (criterion instanceof EncounterDefinition.AfterTicks after && elapsed >= after.ticks()) return true;
            if (criterion instanceof EncounterDefinition.Signal signal && session.signals.contains(signal.name())) return true;
        }
        return false;
    }

    private void transition(EncounterSession session) {
        cancelEntrySkills(session);
        for (UUID id : session.participants.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) scenes.closeOwned(player, session.id);
        }
        session.phaseIndex++;
        session.phaseEnteredTick = Bukkit.getCurrentTick();
        session.signals.clear();
        session.participants.values().forEach(participant -> participant.replaceAttempted = false);
        if (!castEntrySkills(session)) return;
        showMissingScenes(session);
        if (!tracked(session)) return;
        updateHud(session);
    }

    private boolean castEntrySkills(EncounterSession session) {
        LivingEntity mob = session.mob.entity();
        Map<String, Object> variables = variables(session, null);
        for (String skill : session.phase().onEnterSkills()) {
            Optional<SkillExecutionHandle> handle = skills.cast(
                    new SkillInvocation(skill, mob, mob, mob, mob.getLocation(), variables));
            if (!tracked(session)) {
                handle.ifPresent(SkillExecutionHandle::cancel);
                cleanup(session);
                return false;
            }
            handle.ifPresent(session.entryHandles::add);
        }
        return true;
    }

    private boolean tracked(EncounterSession session) {
        return sessions.get(session.id) == session
                && session.id.equals(byMob.get(session.mob.entity().getUniqueId()));
    }

    private void cleanup(EncounterSession session) {
        cancelEntrySkills(session);
        for (UUID id : session.participants.keySet()) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) scenes.closeOwned(player, session.id);
        }
        session.participants.clear();
        session.signals.clear();
    }

    private static void cancelEntrySkills(EncounterSession session) {
        session.entryHandles.forEach(SkillExecutionHandle::cancel);
        session.entryHandles.clear();
    }

    private static Map<String, Object> variables(EncounterSession session, Player player) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("encounter.id", session.definition.id());
        result.put("encounter.instance-id", session.id.toString());
        result.put("phase.id", session.phase().id());
        result.put("phase.index", session.phaseIndex);
        result.put("mob.id", session.mob.definition().id());
        result.put("mob.instance-id", session.mob.instanceId().toString());
        if (player != null) result.put("player.name", player.getName());
        return Map.copyOf(result);
    }

    private EncounterView view(EncounterSession session) {
        return new EncounterView(session.id, session.definition.id(), session.mob.entity().getUniqueId(),
                session.phase().id(), session.phaseIndex, session.participants.size());
    }

    private static boolean eligible(Player player) {
        return player != null && player.isOnline() && player.isValid() && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR;
    }

    private static String localId(String reference) {
        try {
            SkillReference parsed = SkillReference.parse(reference);
            return parsed.namespace() == SkillReference.Namespace.MYTHIC ? "" : parsed.id();
        } catch (IllegalArgumentException exception) {
            return "";
        }
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("EncounterService must run on the server thread");
    }
}
