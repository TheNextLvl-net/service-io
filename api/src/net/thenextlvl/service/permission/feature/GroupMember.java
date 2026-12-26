package net.thenextlvl.service.permission.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Optional;
import java.util.Set;

/**
 * Supported by {@link net.thenextlvl.service.permission.User users} that can be in groups, which is the case if the
 * provider supports {@link Groups}.
 *
 * @since 3.0.0
 */
public interface GroupMember extends Feature {
    /**
     * Returns the groups the user was added to, not the ones those groups inherit.
     *
     * @return a lazy effect that produces the names of the groups
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<String>> getGroups();

    /**
     * Checks whether the user is in a group, directly or because another group inherits it.
     *
     * @param group the name of the group
     * @return a lazy effect that produces {@code true} if the user is in the group
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> inGroup(String group);

    /**
     * Adds the user to a group.
     *
     * @param group the name of the group
     * @return a lazy effect that produces whether something changed, {@code false} if the group does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> addGroup(String group);

    /**
     * Removes the user from a group.
     *
     * @param group the name of the group
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> removeGroup(String group);

    /**
     * Returns the most important group of the user.
     *
     * @return a lazy effect that produces the name of the group, or empty if there is none
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<String>> getPrimaryGroup();

    /**
     * Makes a group the most important one of the user.
     *
     * @param group the name of the group
     * @return a lazy effect that produces whether the primary group changed, {@code false} if the provider picks it on
     * its own, for example by weight; it fails with an {@link UnsupportedOperationException} if there is no way to
     * change it, as on Vault
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setPrimaryGroup(String group);
}
