package net.thenextlvl.service.character.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.character.Skin;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} that look like a player and have a skin of their own.
 *
 * @since 3.0.0
 */
public interface Skinnable extends Feature {
    /**
     * Returns the skin.
     *
     * @return the skin, or empty if the character has the default one, or one the plugin has not loaded or does not tell
     * @since 3.0.0
     */
    @Contract(pure = true)
    Optional<Skin> getSkin();

    /**
     * Sets the skin.
     *
     * @param skin the skin, or {@code null} for the default one
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setSkin(@Nullable Skin skin);
}
