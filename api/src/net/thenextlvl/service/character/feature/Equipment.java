package net.thenextlvl.service.character.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} that can hold items and wear armor.
 * <pre>{@code
 * character.require(Equipment.class).setItem(EquipmentSlot.HAND, ItemStack.of(Material.DIAMOND_SWORD)).fork();
 * }</pre>
 * Every plugin has the hands, head, chest, legs and feet.
 *
 * @since 3.0.0
 */
public interface Equipment extends Feature {
    /**
     * Returns the item in a slot.
     *
     * @param slot the slot
     * @return a copy of the item, which is empty if there is none
     * @since 3.0.0
     */
    @Contract(pure = true)
    ItemStack getItem(EquipmentSlot slot);

    /**
     * Sets the item in a slot.
     *
     * @param slot the slot
     * @param item the item, or {@code null} to remove it
     * @return a lazy effect that produces whether something changed; it fails with an
     * {@link UnsupportedOperationException} if the plugin does not have the slot
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setItem(EquipmentSlot slot, @Nullable ItemStack item);
}
