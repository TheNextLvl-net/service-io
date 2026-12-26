package net.thenextlvl.service.permission;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Set;
import java.util.UUID;

/**
 * The permissions, groups, prefixes and suffixes of players.
 * <pre>{@code
 * final var permissions = Services.require(PermissionController.class);
 * permissions.getUser(player).addGroup("vip").fork();
 * permissions.getUser(player).in(world).setPermission("example.fly", true).fork();
 * permissions.getGroup("vip").setPrefix("[VIP] ").fork();
 * }</pre>
 * Groups can be created and deleted if the provider has the {@link net.thenextlvl.service.Feature feature}
 * {@link net.thenextlvl.service.permission.feature.GroupManagement}. Users and groups have features of their own, see
 * {@link PermissionHolder}.
 *
 * @implSpec A provider without groups and prefixes implements {@link #getPlugin()}, {@link #getName()} and
 * {@link #getUser(UUID)}. The others also override {@link #supportsGroups()}, {@link #getGroup(String)},
 * {@link #getGroups()} and {@link #supportsPrefixes()}.
 * @since 2.2.0
 */
public interface PermissionController extends Controller {
    /**
     * Returns the user of a player. This does not load anything and works for every player.
     *
     * @param player the unique id of the player
     * @return the user
     * @since 3.0.0
     */
    @Contract(pure = true)
    User getUser(UUID player);

    /**
     * Returns the user of a player, like {@link #getUser(UUID)}.
     *
     * @param player the player
     * @return the user
     * @since 3.0.0
     */
    @Contract(pure = true)
    default User getUser(final OfflinePlayer player) {
        return getUser(player.getUniqueId());
    }

    /**
     * Returns whether there are groups that users can be added to.
     *
     * @return {@code true} if groups are supported
     * @since 3.0.0
     */
    @Contract(pure = true)
    default boolean supportsGroups() {
        return false;
    }

    /**
     * Returns whether users, and groups if there are any, can have a prefix and a suffix.
     *
     * @return {@code true} if prefixes and suffixes are supported
     * @since 3.0.0
     */
    @Contract(pure = true)
    default boolean supportsPrefixes() {
        return false;
    }

    /**
     * Returns a group. This does not load or create anything and works for every name; whether the group exists is told
     * by {@link Group#exists()}.
     *
     * @param name the name of the group
     * @return the group
     * @throws UnsupportedOperationException if groups are not {@linkplain #supportsGroups() supported}
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Group getGroup(final String name) {
        throw new UnsupportedOperationException(getName() + " does not support groups");
    }

    /**
     * Returns every group. Providers with separate groups for each world return the groups of all worlds.
     *
     * @return a lazy effect that produces the groups, none if groups are not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<@Unmodifiable Set<Group>> getGroups() {
        return Effect.succeed(Set.of());
    }
}
