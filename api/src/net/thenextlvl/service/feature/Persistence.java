package net.thenextlvl.service.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} and
 * {@link net.thenextlvl.service.character.Character characters} that can either be saved or disappear when the server stops.
 * Without this feature, the plugin decides itself what it saves.
 *
 * @since 3.0.0
 */
public interface Persistence extends Feature {
    /**
     * Checks whether it is saved.
     *
     * @return {@code true} if it is still there after a restart
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean isPersistent();

    /**
     * Sets whether it is saved. Later changes are saved as well.
     *
     * @param persistent whether to save it
     * @return a lazy effect that produces whether something changed; it fails with an
     * {@link UnsupportedOperationException} if the plugin cannot stop saving something it has saved
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setPersistent(boolean persistent);
}
