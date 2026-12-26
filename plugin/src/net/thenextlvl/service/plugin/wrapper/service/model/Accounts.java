package net.thenextlvl.service.plugin.wrapper.service.model;

import org.bukkit.OfflinePlayer;
import org.jspecify.annotations.NullMarked;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.UUID;

/**
 * Account names for wrapped economies and the failures they report when they do not create an account.
 */
@NullMarked
public final class Accounts {
    private Accounts() {
    }

    /**
     * Returns the player itself if the server knows their name, otherwise a view of the player whose
     * {@link OfflinePlayer#getName()} returns the given name. Vault economies get the player, not a name, when they
     * create an account.
     *
     * @param player the owner of the account
     * @param name   the name to create the account under
     * @return a player with a name
     */
    public static OfflinePlayer named(final OfflinePlayer player, final String name) {
        if (player.getName() != null) return player;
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
     * @param owner the owner of the account
     * @return the failure to report
     */
    public static IllegalStateException notCreated(final UUID owner) {
        return new IllegalStateException("The economy refused to create an account for " + owner);
    }
}
