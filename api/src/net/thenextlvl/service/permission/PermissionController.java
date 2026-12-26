package net.thenextlvl.service.permission;

import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.Contract;

import java.util.UUID;

/**
 * The permissions of players, and their groups, prefixes and suffixes.
 * <pre>{@code
 * final var permissions = Services.require(PermissionController.class);
 * permissions.getUser(player).in(world).setPermission("example.fly", true).fork();
 * permissions.getUser(player).require(GroupMember.class).addGroup("vip").fork();
 * permissions.require(Groups.class).getGroup("vip").require(Prefixes.class).setPrefix("[VIP] ").fork();
 * }</pre>
 * Not every provider has groups, so {@link net.thenextlvl.service.permission.feature.Groups} and
 * {@link net.thenextlvl.service.permission.feature.GroupManagement} are {@link net.thenextlvl.service.Feature features}.
 * Users and groups have features of their own, see {@link PermissionHolder}.
 *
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
}
