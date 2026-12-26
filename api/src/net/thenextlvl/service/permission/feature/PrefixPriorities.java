package net.thenextlvl.service.permission.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * Supported by {@link net.thenextlvl.service.permission.PermissionHolder users and groups} that can have several
 * prefixes and suffixes, of which the one with the highest priority applies.
 *
 * @since 3.0.0
 */
public interface PrefixPriorities extends Feature {
    /**
     * Returns the prefixes that are set on the holder itself, not the ones inherited from groups.
     *
     * @return a lazy effect that produces the prefixes by their priority
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Map<Integer, String>> getPrefixes();

    /**
     * Replaces the prefix with a priority.
     *
     * @param prefix   the prefix, or {@code null} to remove it
     * @param priority the priority
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setPrefix(@Nullable String prefix, int priority);

    /**
     * Returns the suffixes that are set on the holder itself, not the ones inherited from groups.
     *
     * @return a lazy effect that produces the suffixes by their priority
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Map<Integer, String>> getSuffixes();

    /**
     * Replaces the suffix with a priority.
     *
     * @param suffix   the suffix, or {@code null} to remove it
     * @param priority the priority
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setSuffix(@Nullable String suffix, int priority);
}
