package net.thenextlvl.service.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Set;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} and
 * {@link net.thenextlvl.service.character.Character characters} that can be hidden from everyone but selected players.
 * <pre>{@code
 * final var viewers = character.require(Viewers.class);
 * viewers.setVisibleByDefault(false).andThen(viewers.addViewer(player)).fork();
 * }</pre>
 * Plugins forget the viewers when the server stops, and some do when a player leaves.
 *
 * @since 3.0.0
 */
public interface Viewers extends Feature {
    /**
     * Checks whether it is visible to players who are not viewers.
     *
     * @return {@code true} if everyone can see it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean isVisibleByDefault();

    /**
     * Sets whether it is visible to players who are not viewers.
     *
     * @param visible whether everyone can see it
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setVisibleByDefault(boolean visible);

    /**
     * Returns the online players who see it although it is not visible by default.
     *
     * @return the viewers
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    Set<Player> getViewers();

    /**
     * Lets a player see it although it is not visible by default. Hide it by default first: some plugins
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
     * Hides it from a viewer again.
     *
     * @param player the player
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> removeViewer(Player player);
}
