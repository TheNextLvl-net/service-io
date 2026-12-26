package net.thenextlvl.service.permission;

import net.thenextlvl.effect.Effect;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A player as the {@link PermissionController permission provider} knows them.
 *
 * @see PermissionHolder
 * @since 3.0.0
 */
public interface User extends PermissionHolder {
    /**
     * Returns the unique id of the player.
     *
     * @return the unique id
     * @since 3.0.0
     */
    @Contract(pure = true)
    UUID getUniqueId();

    @Override
    @Contract(pure = true)
    User in(World world);

    /**
     * Returns the groups the user was added to, not the ones those groups inherit.
     *
     * @return a lazy effect that produces the names of the groups, none if groups are not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<@Unmodifiable Set<String>> getGroups() {
        return Effect.succeed(Set.of());
    }

    /**
     * Checks whether the user is in a group, directly or because another group inherits it.
     *
     * @param group the name of the group
     * @return a lazy effect that produces {@code true} if the user is in the group
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> inGroup(final String group) {
        return Effect.succeed(false);
    }

    /**
     * Adds the user to a group.
     *
     * @param group the name of the group
     * @return a lazy effect that produces whether something changed, {@code false} if the group does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> addGroup(final String group) {
        return Unsupported.change("Groups are");
    }

    /**
     * Removes the user from a group.
     *
     * @param group the name of the group
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> removeGroup(final String group) {
        return Unsupported.change("Groups are");
    }

    /**
     * Returns the most important group of the user.
     *
     * @return a lazy effect that produces the name of the group, or empty if there is none
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<String>> getPrimaryGroup() {
        return Effect.succeed(Optional.empty());
    }

    /**
     * Makes a group the most important one of the user.
     *
     * @param group the name of the group
     * @return a lazy effect that produces whether the primary group changed, {@code false} if the provider picks it on
     * its own, for example by weight
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> setPrimaryGroup(final String group) {
        return Unsupported.change("Changes of the primary group are");
    }
}
