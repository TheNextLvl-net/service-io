package net.thenextlvl.service.economy.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * Supported by economies in which accounts can be created. The others create accounts on their own, for example when a
 * player joins.
 *
 * @since 3.0.0
 */
public interface AccountCreation extends Feature {
    /**
     * Creates the account of a player.
     *
     * @param player the player
     * @return a lazy effect that produces {@code true} if the account was created, {@code false} if it already existed,
     * and fails with an {@link IllegalStateException} if the economy refused to create it, for example because it
     * needs a name and the server does not know the one of the player
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> createAccount(OfflinePlayer player);
}
