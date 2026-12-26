package net.thenextlvl.service.permission;

import net.kyori.adventure.util.TriState;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.FeatureHolder;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * Something that has permissions, a prefix and a suffix: a {@link User} or a {@link Group}.
 * <p>
 * Everything that can require loading or saving is an {@link Effect}, which does nothing until it is run. The
 * {@code getCached} methods answer immediately, for chat formats and placeholders.
 * <p>
 * An effect that changes something produces {@code true} once the provider has accepted and, if it saves changes
 * right away, saved the change. It produces {@code false} if there was nothing to change, for example because the value
 * was already set or the group does not exist. It fails if the change could not be saved, and with an
 * {@link UnsupportedOperationException} if the provider does not support it.
 * <p>
 * Without a world, changes apply everywhere. What is read is what applies to the holder right now, which can depend on
 * the world an online player is in, except for lists, which only contain what applies in every world.
 * {@link #in(World)} selects a world.
 * <p>
 * Not every provider supports the same things. The following are {@link net.thenextlvl.service.Feature features}, look
 * them up with {@link #getFeature(Class)}:
 * <ul>
 *     <li>{@link net.thenextlvl.service.permission.feature.Metadata}</li>
 *     <li>{@link net.thenextlvl.service.permission.feature.PrefixPriorities}</li>
 *     <li>{@link net.thenextlvl.service.permission.feature.Inheritance} and
 *     {@link net.thenextlvl.service.permission.feature.Weight}, only for groups</li>
 * </ul>
 *
 * @implSpec Holders may be used from any thread. Methods returning an {@link Effect} only describe the work and must
 * not do any of it when they are called.
 * @since 2.2.0
 */
public interface PermissionHolder extends FeatureHolder {
    /**
     * Returns the world this holder is limited to.
     *
     * @return the world, or empty if it is not limited to one
     * @since 3.0.0
     */
    @Contract(pure = true)
    Optional<World> getWorld();

    /**
     * Returns the same holder limited to a world: changes only apply there, and what is read is what applies there.
     *
     * @param world the world
     * @return the holder in the world, or this holder if the provider does not distinguish worlds
     * @since 3.0.0
     */
    @Contract(pure = true)
    PermissionHolder in(World world);

    /**
     * Checks a permission, including the ones inherited from groups.
     *
     * @param permission the permission
     * @return a lazy effect that produces whether the permission is granted, denied or not set
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<TriState> checkPermission(String permission);

    /**
     * Checks whether a permission is granted, including the ones inherited from groups.
     *
     * @param permission the permission
     * @return a lazy effect that produces {@code true} if the permission is granted
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> hasPermission(final String permission) {
        return checkPermission(permission).map(TriState.TRUE::equals);
    }

    /**
     * Checks a permission if the holder is in memory, without loading anything.
     *
     * @param permission the permission
     * @return whether the permission is granted, denied or not set, or empty if the holder would have to be loaded
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<TriState> getCachedPermission(final String permission) {
        return Optional.empty();
    }

    /**
     * Returns the permissions that are set on this holder itself, not the ones inherited from groups.
     *
     * @return a lazy effect that produces the permissions, {@code false} for the ones that are denied
     * @implNote Vault cannot list permissions. For its providers these are all permissions of an online player,
     * including inherited ones, and none for everyone else.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Map<String, Boolean>> getPermissions();

    /**
     * Grants or denies a permission.
     *
     * @param permission the permission
     * @param value      {@code true} to grant it, {@code false} to deny it
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setPermission(String permission, boolean value);

    /**
     * Grants a permission.
     *
     * @param permission the permission
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> addPermission(final String permission) {
        return setPermission(permission, true);
    }

    /**
     * Removes a permission from this holder, whether it is granted or denied. It can still be inherited afterward.
     *
     * @param permission the permission
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> removePermission(String permission);

    /**
     * Returns the prefix that applies to this holder, which can be inherited from a group.
     *
     * @return a lazy effect that produces the prefix, or empty if there is none
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<String>> getPrefix() {
        return Effect.succeed(Optional.empty());
    }

    /**
     * Returns the prefix that applies to this holder if it is in memory, without loading anything.
     *
     * @return the prefix, or empty if there is none or it would have to be loaded
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<String> getCachedPrefix() {
        return Optional.empty();
    }

    /**
     * Replaces the prefix of this holder.
     *
     * @param prefix the prefix, or {@code null} to remove it, after which an inherited one can apply
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> setPrefix(@Nullable final String prefix) {
        return Unsupported.change("Prefixes are");
    }

    /**
     * Returns the suffix that applies to this holder, which can be inherited from a group.
     *
     * @return a lazy effect that produces the suffix, or empty if there is none
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<String>> getSuffix() {
        return Effect.succeed(Optional.empty());
    }

    /**
     * Returns the suffix that applies to this holder if it is in memory, without loading anything.
     *
     * @return the suffix, or empty if there is none or it would have to be loaded
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<String> getCachedSuffix() {
        return Optional.empty();
    }

    /**
     * Replaces the suffix of this holder.
     *
     * @param suffix the suffix, or {@code null} to remove it, after which an inherited one can apply
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> setSuffix(@Nullable final String suffix) {
        return Unsupported.change("Suffixes are");
    }
}
