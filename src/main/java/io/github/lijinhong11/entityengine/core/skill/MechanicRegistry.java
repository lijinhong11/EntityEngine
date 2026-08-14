package io.github.lijinhong11.entityengine.core.skill;

import io.github.lijinhong11.entityengine.core.model.MechanicCall;

import java.util.Set;
import java.util.Locale;
import java.util.function.Function;

/** Case-insensitive mechanic factory registry. */
public final class MechanicRegistry {
    private final ComponentRegistry<MechanicFactory> components = new ComponentRegistry<>();
    private Function<MechanicCall, Mechanic> mythic;
    public void register(String name, MechanicFactory factory) { components.register(name, factory); }
    public void registerMythic(Function<MechanicCall, Mechanic> factory) { mythic = factory; }
    public Mechanic compile(MechanicCall call) {
        String name = call.name();
        String normalized = name.toLowerCase(Locale.ROOT);
        if (normalized.startsWith("ee:")) return components.require(name.substring(3)).create(call.args());
        if (normalized.startsWith("mm:")) return requireMythic().apply(call);
        return components.contains(name) ? components.require(name).create(call.args()) : requireMythic().apply(call);
    }
    private Function<MechanicCall, Mechanic> requireMythic() {
        if (mythic == null) throw new IllegalArgumentException("MythicMobs mechanic integration is unavailable");
        return mythic;
    }
    public Set<String> names() { return components.names(); }
}
