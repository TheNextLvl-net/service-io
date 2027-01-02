package net.thenextlvl.service.hologram.line;

import org.bukkit.inventory.ItemStack;

/**
 * A line that shows an item. Some plugins only keep the type of the item.
 *
 * @param item     the item
 * @param settings what the line has besides its content
 * @since 3.0.0
 */
public record ItemLine(ItemStack item, LineSettings settings) implements HologramLine {
    /**
     * Creates a line that shows an item.
     *
     * @since 3.0.0
     */
    public ItemLine {
        item = item.clone();
    }

    /**
     * Creates a line with the default settings.
     *
     * @param item the item
     * @since 3.0.0
     */
    public ItemLine(final ItemStack item) {
        this(item, LineSettings.DEFAULT);
    }

    @Override
    public ItemLine withSettings(final LineSettings settings) {
        return new ItemLine(item, settings);
    }

    @Override
    public ItemStack item() {
        return item.clone();
    }
}
