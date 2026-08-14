package io.github.lijinhong11.entityengine.core.skill;

import io.github.lijinhong11.entityengine.core.model.ConditionCall;

import java.util.Set;
import java.util.Locale;
import java.util.function.Function;

/** Case-insensitive condition factory registry. */
public final class ConditionRegistry {
    private final ComponentRegistry<ConditionFactory> components = new ComponentRegistry<>();
    private Function<ConditionCall, Condition> mythic;
    public void register(String name, ConditionFactory factory) { components.register(name, factory); }
    public void registerMythic(Function<ConditionCall, Condition> factory) { mythic = factory; }
    public Condition compile(ConditionCall call) {
        String name = call.name();
        String normalized = name.toLowerCase(Locale.ROOT);
        Condition condition;
        if (normalized.startsWith("ee:")) condition = components.require(name.substring(3)).create(call.args());
        else if (normalized.startsWith("mm:")) condition = requireMythic().apply(call);
        else condition = components.contains(name) ? components.require(name).create(call.args()) : requireMythic().apply(call);
        return call.negated() ? context -> !condition.test(context) : condition;
    }
    private Function<ConditionCall, Condition> requireMythic() {
        if (mythic == null) throw new IllegalArgumentException("MythicMobs condition integration is unavailable");
        return mythic;
    }
    public Set<String> names() { return components.names(); }
}
