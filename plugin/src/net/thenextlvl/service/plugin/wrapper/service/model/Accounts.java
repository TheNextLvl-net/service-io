package net.thenextlvl.service.plugin.wrapper.service.model;

import org.bukkit.OfflinePlayer;
import org.jspecify.annotations.NullMarked;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * Account names for wrapped economies and the failures they report when they do not create an account.
 */
@NullMarked
public final class Accounts {
    private Accounts() {
    }

    /**
     * Returns the name to create an account under: the player's name, or for a player whose name the server does not
     * know, the first 16 hexadecimal digits of their UUID, which fits Minecraft's limit for player names.
     *
     * @param player the owner of the account
     * @return the account name
     */
    public static String name(final OfflinePlayer player) {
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
    public static OfflinePlayer named(final OfflinePlayer player) {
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
     * Creates the failure for an account the economy refused to create.
     *
     * @param player the owner of the account
     * @return the failure to report
     */
    public static IllegalStateException notCreated(final OfflinePlayer player) {
        return new IllegalStateException("The economy refused to create an account for " + player.getUniqueId());
    }
}
