package net.thenextlvl.service.hologram.line;

import org.bukkit.inventory.ItemStack;

/**
 * A line that shows an item. Some plugins only keep the type of the item.
 *
 * @param item the item
 * @since 3.0.0
 */
public record ItemLine(ItemStack item) implements HologramLine {
    /**
     * Creates a line that shows an item.
     */
    public ItemLine {
        item = item.clone();
    }

    @Override
    public ItemStack item() {
        return item.clone();
    }
}
