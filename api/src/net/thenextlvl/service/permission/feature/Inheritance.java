package net.thenextlvl.service.permission.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Set;

/**
 * Supported by {@link net.thenextlvl.service.permission.Group groups} that can inherit from other groups.
 *
 * @since 3.0.0
 */
public interface Inheritance extends Feature {
    /**
     * Returns the groups that this group inherits, not the ones those groups inherit.
     *
     * @return a lazy effect that produces the names of the groups
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<String>> getParents();

    /**
     * Makes this group inherit another one.
     *
     * @param group the name of the other group
     * @return a lazy effect that produces whether something changed, {@code false} if the other group does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> addParent(String group);

    /**
     * Stops this group from inheriting another one.
     *
     * @param group the name of the other group
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> removeParent(String group);
}
