package net.thenextlvl.service.permission.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Supported by {@link net.thenextlvl.service.permission.PermissionHolder users and groups} that can hold any other
 * value, such as the number of homes a player may have.
 * <pre>{@code
 * user.getFeature(Metadata.class).ifPresent(metadata -> metadata.setMetadata("max-homes", "3").fork());
 * }</pre>
 *
 * @since 3.0.0
 */
public interface Metadata extends Feature {
    /**
     * Returns the value of a key that applies to the holder, which can be inherited from a group.
     *
     * @param key the key
     * @return a lazy effect that produces the value, or empty if it is not set
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<String>> getMetadata(String key);

    /**
     * Replaces the value of a key.
     *
     * @param key   the key
     * @param value the value, or {@code null} to remove it
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setMetadata(String key, @Nullable String value);
}
