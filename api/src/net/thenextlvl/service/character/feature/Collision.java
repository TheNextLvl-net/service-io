package net.thenextlvl.service.character.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} that can push players or let them walk through.
 *
 * @since 3.0.0
 */
public interface Collision extends Feature {
    /**
     * Checks whether the character collides with players.
     *
     * @return {@code true} if players cannot walk through the character
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean isCollidable();

    /**
     * Sets whether the character collides with players.
     *
     * @param collidable whether players cannot walk through the character
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setCollidable(boolean collidable);
}
