package io.github.lijinhong11.entityengine.core.skill;

import io.github.lijinhong11.entityengine.core.model.TargeterCall;

import java.util.Set;
import java.util.Locale;
import java.util.function.Function;

/** Case-insensitive targeter factory registry. */
public final class TargeterRegistry {
    private final ComponentRegistry<TargeterFactory> components = new ComponentRegistry<>();
    private Function<TargeterCall, Targeter> mythic;
    public void register(String name, TargeterFactory factory) { components.register(name, factory); }
    public void registerMythic(Function<TargeterCall, Targeter> factory) { mythic = factory; }
    public Targeter compile(TargeterCall call) {
        String name = call.name();
        String normalized = name.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("ee:")) return components.require(name.substring(3)).create(call.args());
        if (normalized.startsWith("mm:")) return requireMythic().apply(call);
        return components.contains(name) ? components.require(name).create(call.args()) : requireMythic().apply(call);
    }
    private Function<TargeterCall, Targeter> requireMythic() {
        if (mythic == null) throw new IllegalArgumentException("MythicMobs targeter integration is unavailable");
        return mythic;
    }
    public Set<String> names() { return components.names(); }
}
