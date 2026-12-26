package net.thenextlvl.service.hologram;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Location;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.Optional;

/**
 * The holograms of a plugin.
 * <pre>{@code
 * final var holograms = Services.require(HologramController.class);
 * holograms.createHologram("welcome", location,
 *         HologramLine.text(Component.text("Welcome!")),
 *         HologramLine.item(ItemStack.of(Material.DIAMOND))
 * ).fork();
 * }</pre>
 * Effects switch to the thread that owns the hologram by themselves, so they can be run from any thread.
 *
 * @since 2.2.0
 */
public interface HologramController extends Controller {
    /**
     * Returns a hologram by its name.
     *
     * @param name the name
     * @return the hologram, or empty if there is none with the name
     * @since 2.2.0
     */
    @Contract(pure = true)
    Optional<Hologram> getHologram(String name);

    /**
     * Returns all holograms that are loaded, including those of other plugins.
     *
     * @return the holograms
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    List<Hologram> getHolograms();

    /**
     * Checks whether a new hologram can show the given lines. Some plugins show either text or one item or block, but
     * not both in one hologram, and not every plugin can show entities or supports every {@linkplain
     * net.thenextlvl.service.hologram.line.LineSettings setting} of a line.
     *
     * @param lines the lines
     * @return {@code true} if {@link #createHologram(String, Location, List)} accepts the lines
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canDisplay(List<? extends HologramLine> lines);

    /**
     * Creates a hologram. If it has {@link net.thenextlvl.service.hologram.feature.Persistence}, it is gone after a
     * restart unless that is changed; otherwise, the plugin decides whether it is saved.
     *
     * @param name     the name, which some plugins limit to letters, digits, dashes and underscores
     * @param location the location
     * @param lines    the lines, from top to bottom
     * @return a lazy effect that produces the hologram; it fails with an {@link IllegalArgumentException} if the name
     * is taken or not valid, and with an {@link UnsupportedOperationException} if the lines {@linkplain
     * #canDisplay(List) cannot be displayed}
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Hologram> createHologram(String name, Location location, List<? extends HologramLine> lines);

    /**
     * Creates a hologram, like {@link #createHologram(String, Location, List)}.
     *
     * @param name     the name
     * @param location the location
     * @param lines    the lines, from top to bottom
     * @return a lazy effect that produces the hologram
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Hologram> createHologram(final String name, final Location location, final HologramLine... lines) {
        return createHologram(name, location, List.of(lines));
    }

    /**
     * Deletes a hologram, also from disk.
     *
     * @param hologram the hologram
     * @return a lazy effect that produces {@code true} if the hologram was deleted, {@code false} if it did not exist
     * @since 2.2.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteHologram(Hologram hologram);
}
