package net.thenextlvl.service.character.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} that turn to players who come close.
 *
 * @since 3.0.0
 */
public interface LookAtPlayers extends Feature {
    /**
     * Returns up to which distance the character looks at players.
     *
     * @return the distance in blocks, or 0 if the character does not look at players
     * @since 3.0.0
     */
    @Contract(pure = true)
    double getLookRange();

    /**
     * Sets up to which distance the character looks at players. Some plugins only keep whole blocks and round up.
     *
     * @param range the distance in blocks, or 0 to stop looking at players
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setLookRange(double range);
}
