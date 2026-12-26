package net.thenextlvl.service.hologram;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.FeatureHolder;
import net.thenextlvl.service.NativeAccess;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.function.Consumer;

/**
 * A hologram: lines of text, items, blocks and entities at a location.
 * <pre>{@code
 * hologram.setLines(HologramLine.text(Component.text("Hello"))).fork();
 * hologram.editLines(lines -> lines.set(0, HologramLine.text(Component.text("Bye")))).fork();
 * hologram.require(Viewers.class).setVisibleByDefault(false).fork();
 * }</pre>
 * What not every plugin can do is a {@link net.thenextlvl.service.Feature feature}:
 * {@link net.thenextlvl.service.hologram.feature.Persistence},
 * {@link net.thenextlvl.service.hologram.feature.Viewers},
 * {@link net.thenextlvl.service.hologram.feature.ViewPermission},
 * {@link net.thenextlvl.service.hologram.feature.Styling} and
 * {@link net.thenextlvl.service.hologram.feature.Pages}.
 *
 * @see HologramController
 * @since 2.2.0
 */
public interface Hologram extends FeatureHolder, NativeAccess {
    /**
     * Returns the name of the hologram.
     *
     * @return the name
     * @since 2.2.0
     */
    @Contract(pure = true)
    String getName();

    /**
     * Returns the location of the hologram.
     *
     * @return a copy of the location
     * @since 2.2.0
     */
    @Contract(value = "-> new", pure = true)
    Location getLocation();

    /**
     * Moves the hologram.
     *
     * @param location the new location, which can be in another world
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> teleport(Location location);

    /**
     * Returns the lines from top to bottom. If the hologram has {@link net.thenextlvl.service.hologram.feature.Pages},
     * these are the lines of the first page.
     *
     * @return the lines
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    List<HologramLine> getLines();

    /**
     * Changes the lines through a list of them, which can be modified in every way.
     * <pre>{@code
     * hologram.editLines(lines -> lines.addFirst(HologramLine.item(item))).fork();
     * }</pre>
     * A plugin that shows only one kind of content in a hologram cannot change its kind afterward.
     *
     * @param change changes the list; it runs on the thread that owns the hologram
     * @return a lazy effect that produces whether something changed; it fails with an
     * {@link UnsupportedOperationException} if the hologram cannot show the new lines, and changes nothing then
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> editLines(Consumer<? super List<HologramLine>> change);

    /**
     * Replaces all lines, like {@link #editLines(Consumer)}.
     *
     * @param lines the new lines, from top to bottom
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> setLines(final List<? extends HologramLine> lines) {
        final var copy = List.copyOf(lines);
        return editLines(current -> {
            current.clear();
            current.addAll(copy);
        });
    }

    /**
     * Replaces all lines, like {@link #setLines(List)}.
     *
     * @param lines the new lines, from top to bottom
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> setLines(final HologramLine... lines) {
        return setLines(List.of(lines));
    }

    /**
     * Checks whether a player may see the hologram, no matter how far away they are.
     *
     * @param player the player
     * @return {@code true} if the hologram is shown to the player once they are close enough
     * @since 2.2.0
     */
    @Contract(pure = true)
    boolean canSee(Player player);
}
