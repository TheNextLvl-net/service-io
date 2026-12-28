package net.thenextlvl.service.character.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} with a view distance of their own.
 *
 * @since 3.0.0
 */
public interface ViewDistance extends Feature {
    /**
     * Returns up to which distance players see the character.
     *
     * @return the distance in blocks, or empty if it is the default of the plugin
     * @since 3.0.0
     */
    @Contract(pure = true)
    Optional<Integer> getViewDistance();

    /**
     * Sets up to which distance players see the character.
     *
     * @param distance the distance in blocks, or {@code null} for the default of the plugin
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setViewDistance(@Nullable Integer distance);
}
