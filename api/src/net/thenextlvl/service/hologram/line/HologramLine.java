package net.thenextlvl.service.hologram.line;

import net.kyori.adventure.text.Component;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Contract;

/**
 * What a line of a hologram shows. Lines are values: to change a line, replace it with another one.
 *
 * @see net.thenextlvl.service.hologram.Hologram#editLines(java.util.function.Consumer)
 * @since 2.2.0
 */
public sealed interface HologramLine permits TextLine, ItemLine, BlockLine, EntityLine {
    /**
     * Creates a line that shows text. Placeholders of PlaceholderAPI in it are replaced if the
     * plugin of the hologram supports them.
     *
     * @param text the text
     * @return the line
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static TextLine text(final Component text) {
        return new TextLine(text);
    }

    /**
     * Creates a line that shows an item.
     *
     * @param item the item
     * @return the line
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static ItemLine item(final ItemStack item) {
        return new ItemLine(item);
    }

    /**
     * Creates a line that shows a block.
     *
     * @param block the block
     * @return the line
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static BlockLine block(final BlockData block) {
        return new BlockLine(block);
    }

    /**
     * Creates a line that shows an entity.
     *
     * @param type the type of the entity
     * @return the line
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static EntityLine entity(final EntityType type) {
        return new EntityLine(type);
    }
}
