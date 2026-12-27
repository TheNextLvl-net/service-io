package net.thenextlvl.service.character.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} that can be larger or smaller than usual.
 *
 * @since 3.0.0
 */
public interface Scale extends Feature {
    /**
     * Returns the size of the character.
     *
     * @return the factor, 1 for the usual size
     * @since 3.0.0
     */
    @Contract(pure = true)
    double getScale();

    /**
     * Sets the size of the character. Minecraft limits it to between 0.0625 and 16.
     *
     * @param scale the factor, 1 for the usual size
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setScale(double scale);
}
