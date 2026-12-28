package net.thenextlvl.service.character.feature;

import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} that can have a glowing outline.
 *
 * @since 3.0.0
 */
public interface Glowing extends Feature {
    /**
     * Returns the color of the outline.
     *
     * @return the color, or empty if the character does not glow
     * @since 3.0.0
     */
    @Contract(pure = true)
    Optional<NamedTextColor> getGlowColor();

    /**
     * Sets the color of the outline.
     *
     * @param color the color, or {@code null} if the character does not glow
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setGlowColor(@Nullable NamedTextColor color);
}
