package net.thenextlvl.service.economy.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.UUID;

/**
 * Supported by economies in which accounts can be created. The others create accounts on their own, for example when a
 * player joins.
 *
 * @since 3.0.0
 */
public interface AccountCreation extends Feature {
    /**
     * Creates the account of a player.
     * <p>
     * Some economies store the name of a player and refuse to create an account while the server does not know it.
     *
     * @param player the player
     * @return a lazy effect that produces {@code true} if the account was created, {@code false} if it already existed,
     * and fails with an {@link IllegalStateException} if the economy refused to create it
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> createAccount(OfflinePlayer player);

    /**
     * Creates the account of a player, like {@link #createAccount(OfflinePlayer)}.
     *
     * @param owner the unique id of the player
     * @return a lazy effect like the one of {@link #createAccount(OfflinePlayer)}
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> createAccount(final UUID owner) {
        return Effect.defer(() -> createAccount(Bukkit.getOfflinePlayer(owner)));
    }
}
