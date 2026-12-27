package net.thenextlvl.service.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} and
 * {@link net.thenextlvl.service.character.Character characters} that can require a permission to be seen.
 *
 * @since 3.0.0
 */
public interface ViewPermission extends Feature {
    /**
     * Returns the permission a player needs to see it.
     *
     * @return the permission, or empty if none is needed
     * @since 3.0.0
     */
    @Contract(pure = true)
    Optional<String> getViewPermission();

    /**
     * Sets the permission a player needs to see it.
     *
     * @param permission the permission, or {@code null} if none is needed
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setViewPermission(@Nullable String permission);
}
