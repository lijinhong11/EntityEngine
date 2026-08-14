package io.github.lijinhong11.entityengine.core.skill;

import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Mutable state local to one execution tree. */
public final class SkillContext {
    static final class Control {
        int budget;
        boolean cancelled;

        Control(int budget) { this.budget = budget; }
    }

    private final SkillInvocation invocation;
    private final int depth;
    private final Control control;
    private final Map<String, Object> variables;
    private List<Entity> entityTargets;
    private List<Location> locationTargets;

    public SkillContext(SkillInvocation invocation, int budget) {
        this(invocation, 0, new Control(budget), new LinkedHashMap<>(invocation.variables()),
                invocation.initialTarget() == null ? List.of() : List.of(invocation.initialTarget()), List.of());
        if (budget < 1) throw new IllegalArgumentException("budget must be positive");
    }

    private SkillContext(SkillInvocation invocation, int depth, Control control, Map<String, Object> variables,
                         List<Entity> entityTargets, List<Location> locationTargets) {
        this.invocation = Objects.requireNonNull(invocation, "invocation");
        this.depth = depth;
        this.control = control;
        this.variables = variables;
        setTargets(entityTargets, locationTargets);
    }

    public SkillInvocation invocation() { return invocation; }
    public Entity caster() { return invocation.caster(); }
    public Entity trigger() { return invocation.trigger(); }
    public Location origin() { return invocation.origin(); }
    public int depth() { return depth; }
    public int remainingBudget() { return control.budget; }
    public boolean cancelled() { return control.cancelled; }
    public void cancel() { control.cancelled = true; }
    public Map<String, Object> variables() { return variables; }
    public List<Entity> entityTargets() { return entityTargets; }
    public List<Location> locationTargets() { return locationTargets; }
    public Entity target() { return entityTargets.isEmpty() ? null : entityTargets.getFirst(); }

    public void setTargets(List<? extends Entity> entities, List<Location> locations) {
        entityTargets = List.copyOf(Objects.requireNonNull(entities, "entities"));
        List<Location> copy = new ArrayList<>();
        for (Location location : Objects.requireNonNull(locations, "locations")) copy.add(location.clone());
        locationTargets = List.copyOf(copy);
    }

    SkillContext nested() {
        return new SkillContext(invocation, depth + 1, control, variables, entityTargets, locationTargets);
    }

    boolean consumeBudget() {
        return !control.cancelled && control.budget-- > 0;
    }
}
