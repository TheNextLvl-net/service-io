package net.thenextlvl.service.hologram.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} that can either be saved or disappear when the server stops.
 * Without this feature, the plugin decides itself which holograms it saves.
 *
 * @since 3.0.0
 */
public interface Persistence extends Feature {
    /**
     * Checks whether the hologram is saved.
     *
     * @return {@code true} if the hologram is still there after a restart
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean isPersistent();

    /**
     * Sets whether the hologram is saved. Later changes to a saved hologram are saved as well.
     *
     * @param persistent whether to save the hologram
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setPersistent(boolean persistent);
}
