package io.github.lijinhong11.entityengine.core.skill;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

final class ComponentRegistry<F> {
    private final Map<String, F> factories = new LinkedHashMap<>();

    void register(String name, F factory) {
        String key = key(name);
        if (factories.putIfAbsent(key, Objects.requireNonNull(factory, "factory")) != null) {
            throw new IllegalArgumentException("Duplicate component: " + name);
        }
    }

    F require(String name) {
        F factory = factories.get(key(name));
        if (factory == null) throw new IllegalArgumentException("Unknown component: " + name);
        return factory;
    }

    boolean contains(String name) { return factories.containsKey(key(name)); }

    Set<String> names() { return Set.copyOf(factories.keySet()); }

    private static String key(String name) {
        String key = Objects.requireNonNull(name, "name").trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) throw new IllegalArgumentException("Component name must not be blank");
        return key;
    }
}
