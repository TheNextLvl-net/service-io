package net.thenextlvl.service.plugin.wrapper;

import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.User;
import org.bukkit.Server;
import org.bukkit.World;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Finds users and groups by the names of players and worlds, which is how Vault identifies them. An unknown world
 * selects the global scope, see {@code docs/adr/0008-multi-world-fallback.md}.
 *
 * @param controller the permission provider
 * @param server     the server
 */
public record Holders(PermissionController controller, Server server) {
    /**
     * Returns a user.
     *
     * @param player the name of the player
     * @param world  the name of the world
     * @return the user, or empty if the server does not know the player
     */
    public Optional<User> user(@Nullable final String player, @Nullable final String world) {
        return Optional.ofNullable(player)
                .map(server::getOfflinePlayerIfCached)
                .map(controller::getUser)
                .map(user -> world(world).map(user::in).orElse(user));
    }

    /**
     * Returns the group of a world, or the global one if the world does not have the group.
     *
     * @param name  the name of the group
     * @param world the name of the world
     * @return the group, which may not exist
     */
    public Group group(final String name, @Nullable final String world) {
        final var group = controller.getGroup(name);
        return world(world).map(group::in)
                .filter(scoped -> Blocking.await(scoped.exists(), false, controller.getName()))
                .orElse(group);
    }

    private Optional<World> world(@Nullable final String world) {
        return Optional.ofNullable(world).map(server::getWorld);
    }
}
