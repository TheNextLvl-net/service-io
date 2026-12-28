package net.thenextlvl.service.character.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} that look like a player and can be shown in the list of online players.
 *
 * @since 3.0.0
 */
public interface TabList extends Feature {
    /**
     * Checks whether the character is shown in the list of online players.
     *
     * @return {@code true} if the character is listed
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean isListed();

    /**
     * Sets whether the character is shown in the list of online players.
     *
     * @param listed whether to list the character
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setListed(boolean listed);
}
