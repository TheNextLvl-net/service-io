package net.thenextlvl.service.permission.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Supported by {@link net.thenextlvl.service.permission.PermissionHolder users and groups} that can have a prefix and a
 * suffix.
 * <pre>{@code
 * permissions.getUser(player).require(Prefixes.class).getCachedPrefix().orElse("");
 * }</pre>
 *
 * @since 3.0.0
 */
public interface Prefixes extends Feature {
    /**
     * Returns the prefix that applies to the holder, which can be inherited from a group.
     *
     * @return a lazy effect that produces the prefix, or empty if there is none
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<String>> getPrefix();

    /**
     * Returns the prefix that applies to the holder if it is in memory, without loading anything.
     *
     * @return the prefix, or empty if there is none or it would have to be loaded
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<String> getCachedPrefix() {
        return Optional.empty();
    }

    /**
     * Replaces the prefix of the holder.
     *
     * @param prefix the prefix, or {@code null} to remove it, after which an inherited one can apply
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setPrefix(@Nullable String prefix);

    /**
     * Returns the suffix that applies to the holder, which can be inherited from a group.
     *
     * @return a lazy effect that produces the suffix, or empty if there is none
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<String>> getSuffix();

    /**
     * Returns the suffix that applies to the holder if it is in memory, without loading anything.
     *
     * @return the suffix, or empty if there is none or it would have to be loaded
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<String> getCachedSuffix() {
        return Optional.empty();
    }

    /**
     * Replaces the suffix of the holder.
     *
     * @param suffix the suffix, or {@code null} to remove it, after which an inherited one can apply
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setSuffix(@Nullable String suffix);
}
