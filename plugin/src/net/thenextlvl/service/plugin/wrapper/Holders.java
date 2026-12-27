package net.thenextlvl.service.plugin.wrapper;

import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.permission.feature.Prefixes;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.World;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * Finds users and groups by the names of players and worlds, which is how Vault identifies them. An unknown world
 * selects the global scope, see {@code docs/adr/0006-multi-world-fallback.md}.
 *
 * @param controller the permission provider
 * @param server     the server
 */
public record Holders(PermissionController controller, Server server) {
    /**
     * Returns whether users of a provider can have prefixes, which is asked of the user of nobody.
     *
     * @param controller the permission provider
     * @return {@code true} if users have the feature {@link Prefixes}
     */
    public static boolean hasPrefixes(final PermissionController controller) {
        return controller.getUser(new UUID(0, 0)).hasFeature(Prefixes.class);
    }

    /**
     * Returns a user.
     *
     * @param player the name of the player
     * @param world  the name of the world
     * @return the user, or empty if the server does not know the player
     */
    public Optional<User> user(@Nullable final String player, @Nullable final String world) {
        return user(player(player), world);
    }

    /**
     * Returns a user.
     *
     * @param player the player
     * @param world  the name of the world
     * @return the user, or empty if there is no player
     */
    public Optional<User> user(@Nullable final OfflinePlayer player, @Nullable final String world) {
        return Optional.ofNullable(player)
                .map(controller::getUser)
                .map(user -> world(world).map(user::in).orElse(user));
    }

    /**
     * Returns a player by name. Looking one up is slower than most permission checks, so callers that have the player
     * should use it.
     *
     * @param name the name of the player
     * @return the player, or {@code null} if the server does not know the name
     */
    public @Nullable OfflinePlayer player(@Nullable final String name) {
        return name != null ? server.getOfflinePlayerIfCached(name) : null;
    }

    /**
     * Returns the group of a world, or the global one if the world does not have the group.
     *
     * @param name  the name of the group
     * @param world the name of the world
     * @return the group, which may not exist
     */
    public Group group(final String name, @Nullable final String world) {
        final var group = controller.require(Groups.class).getGroup(name);
        return world(world).map(group::in)
                .filter(scoped -> Blocking.await(scoped.exists(), false, controller.getName()))
                .orElse(group);
    }

    private Optional<World> world(@Nullable final String world) {
        return Optional.ofNullable(world).map(server::getWorld);
    }
}
