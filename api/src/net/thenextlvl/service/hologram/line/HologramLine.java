package net.thenextlvl.service.hologram.line;

import net.kyori.adventure.text.Component;
import net.thenextlvl.service.hologram.HologramStyle;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Contract;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;

/**
 * What a line of a hologram shows. Lines are values: to change a line, replace it with another one.
 * <pre>{@code
 * HologramLine.text(Component.text("Staff only")).withViewPermission("server.staff").withOffset(0, 0.5f, 0);
 * }</pre>
 *
 * @see net.thenextlvl.service.hologram.Hologram#editLines(java.util.function.Consumer)
 * @since 2.2.0
 */
public sealed interface HologramLine permits TextLine, ItemLine, BlockLine, EntityLine, PagedLine {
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

    /**
     * Creates a line that shows one line after the other, which not every plugin {@linkplain
     * net.thenextlvl.service.hologram.HologramController#canDisplay(List) can display}.
     *
     * @param interval how long each line is shown, at least one tick
     * @param pages    the lines, at least one
     * @return the line
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    static PagedLine paged(final Duration interval, final HologramLine... pages) {
        return new PagedLine(List.of(pages), interval);
    }

    /**
     * Returns what the line has besides its content.
     *
     * @return the settings
     * @since 3.0.0
     */
    @Contract(pure = true)
    LineSettings settings();

    /**
     * Returns a line with the same content and other settings.
     *
     * @param settings the settings
     * @return the new line
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    HologramLine withSettings(LineSettings settings);

    /**
     * Returns this line moved from its usual place.
     *
     * @param x how far on the x-axis
     * @param y how far on the y-axis
     * @param z how far on the z-axis
     * @return the new line
     * @since 3.0.0
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    default HologramLine withOffset(final float x, final float y, final float z) {
        return withSettings(settings().withOffset(new Vector3f(x, y, z)));
    }

    /**
     * Returns this line with its own style.
     *
     * @param style how the line looks, or {@code null} to look like the hologram
     * @return the new line
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    default HologramLine withStyle(final @Nullable HologramStyle style) {
        return withSettings(settings().withStyle(style));
    }

    /**
     * Returns this line with a permission that is required to see it.
     *
     * @param permission the permission, or {@code null} for none
     * @return the new line
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    default HologramLine withViewPermission(final @Nullable String permission) {
        return withSettings(settings().withViewPermission(permission));
    }
}
