package net.thenextlvl.service.plugin.wrapper.service;

import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * Account names for wrapped economies and the failures they report when they do not create an account.
 */
@NullMarked
final class Accounts {
    private Accounts() {
    }

    /**
     * Returns the name to create an account under: the player's name, or for a player whose name the server does not
     * know, the first 16 hexadecimal digits of their UUID, which fits Minecraft's limit for player names.
     *
     * @param player the owner of the account
     * @return the account name
     */
    static String name(final OfflinePlayer player) {
        final var name = player.getName();
        return name != null ? name : player.getUniqueId().toString().replace("-", "").substring(0, 16);
    }

    /**
     * Returns the player itself if the server knows their name, otherwise a view of the player whose
     * {@link OfflinePlayer#getName()} returns {@link #name(OfflinePlayer)}. Vault economies get the player, not a name,
     * and some of them need the name.
     *
     * @param player the owner of the account
     * @return a player with a name
     */
    static OfflinePlayer named(final OfflinePlayer player) {
        if (player.getName() != null) return player;
        final var name = name(player);
        return (OfflinePlayer) Proxy.newProxyInstance(OfflinePlayer.class.getClassLoader(), new Class<?>[]{OfflinePlayer.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getName") && method.getParameterCount() == 0) return name;
                    if (method.getName().equals("equals") && method.getParameterCount() == 1)
                        return proxy == args[0] || player.equals(args[0]);
                    try {
                        return method.invoke(player, args);
                    } catch (final InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    /**
     * Creates the failure for an account the economy did not create.
     *
     * @param player the owner of the account
     * @param world  the world of the account, or {@code null} for a global account
     * @param exists whether the economy has an account for the player after refusing to create one
     * @return the failure to report
     */
    static IllegalStateException notCreated(final OfflinePlayer player, @Nullable final World world, final boolean exists) {
        final var where = world != null ? " in world " + world.key() : "";
        return new IllegalStateException(exists
                ? "Account for " + player.getUniqueId() + where + " already exists"
                : "The economy refused to create an account for " + player.getUniqueId() + where);
    }
}
