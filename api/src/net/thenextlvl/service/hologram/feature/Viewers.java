package net.thenextlvl.service.hologram.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Set;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} that can be hidden from everyone but selected players.
 * <pre>{@code
 * final var viewers = hologram.require(Viewers.class);
 * viewers.setVisibleByDefault(false).andThen(viewers.addViewer(player)).fork();
 * }</pre>
 * Plugins forget the viewers when the server stops, and some do when a player leaves.
 *
 * @since 3.0.0
 */
public interface Viewers extends Feature {
    /**
     * Checks whether the hologram is visible to players who are not viewers.
     *
     * @return {@code true} if everyone can see the hologram
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean isVisibleByDefault();

    /**
     * Sets whether the hologram is visible to players who are not viewers.
     *
     * @param visible whether everyone can see the hologram
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setVisibleByDefault(boolean visible);

    /**
     * Returns the online players who see the hologram although it is not visible by default.
     *
     * @return the viewers
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    Set<Player> getViewers();

    /**
     * Lets a player see the hologram although it is not visible by default. Hide it by default first: some plugins
     * have no viewers for a hologram everyone can see, and change nothing then.
     *
     * @param player the player
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> addViewer(Player player);

    /**
     * Hides the hologram from a viewer again.
     *
     * @param player the player
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> removeViewer(Player player);
}
