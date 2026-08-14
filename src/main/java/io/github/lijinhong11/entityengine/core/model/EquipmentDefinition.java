package io.github.lijinhong11.entityengine.core.model;

import org.bukkit.inventory.EquipmentSlot;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class EquipmentDefinition {
    private final EnumMap<EquipmentSlot, ItemSpec> items;

    public EquipmentDefinition(Map<EquipmentSlot, ItemSpec> items) {
        Objects.requireNonNull(items, "items");
        this.items = new EnumMap<>(EquipmentSlot.class);
        items.forEach((slot, item) -> this.items.put(
                Objects.requireNonNull(slot, "equipment slot"), Objects.requireNonNull(item, "item")));
    }

    public Map<EquipmentSlot, ItemSpec> items() {
        return Collections.unmodifiableMap(new EnumMap<>(items));
    }

    public Optional<ItemSpec> item(EquipmentSlot slot) {
        return Optional.ofNullable(items.get(Objects.requireNonNull(slot, "slot")));
    }

    public record ItemSpec(String identifier, int amount) {
        public ItemSpec {
            identifier = Objects.requireNonNull(identifier, "identifier").trim();
            if (identifier.isEmpty()) throw new IllegalArgumentException("Item identifier must not be blank");
            if (amount <= 0) throw new IllegalArgumentException("Item amount must be positive");
        }
    }
}
