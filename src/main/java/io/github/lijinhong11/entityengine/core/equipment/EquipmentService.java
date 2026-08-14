package io.github.lijinhong11.entityengine.core.equipment;

import io.github.lijinhong11.entityengine.core.model.EquipmentDefinition;
import org.bukkit.Material;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public final class EquipmentService {
    private final ItemResolver fallback;

    public EquipmentService() {
        this(null);
    }

    public EquipmentService(ItemResolver fallback) {
        this.fallback = fallback;
    }

    public Optional<ItemStack> resolve(String identifier, int amount) {
        Objects.requireNonNull(identifier, "identifier");
        Material material = Material.matchMaterial(identifier);
        if (material == null) material = Material.matchMaterial(identifier.toUpperCase(Locale.ROOT));
        ItemStack item = material != null && material.isItem() ? new ItemStack(material) : null;
        if (item == null && fallback != null) item = fallback.resolve(identifier).map(ItemStack::clone).orElse(null);
        if (item == null) return Optional.empty();
        item.setAmount(amount);
        return Optional.of(item);
    }

    public void apply(LivingEntity entity, EquipmentDefinition definition) {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(definition, "definition");
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null) return;
        definition.items().forEach((slot, spec) ->
                resolve(spec.identifier(), spec.amount()).ifPresent(item -> equipment.setItem(slot, item)));
    }
}
