package io.github.lijinhong11.entityengine.core.equipment;

import org.bukkit.inventory.ItemStack;

import java.util.Optional;

@FunctionalInterface
public interface ItemResolver {
    Optional<ItemStack> resolve(String identifier);
}
