package net.thenextlvl.service.economy;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * An economy that holds an account for each player.
 * <pre>{@code
 * Services.find(EconomyController.class).ifPresent(economy ->
 *         economy.getAccount(player).deposit(100).fork());
 * }</pre>
 * Not every economy supports the same things. The following are {@link net.thenextlvl.service.Feature features}, look
 * them up with {@link #getFeature(Class)}:
 * <ul>
 *     <li>{@link net.thenextlvl.service.economy.feature.AccountCreation}</li>
 *     <li>{@link net.thenextlvl.service.economy.feature.AccountDeletion}</li>
 *     <li>{@link net.thenextlvl.service.economy.feature.Leaderboard}</li>
 *     <li>{@link net.thenextlvl.service.economy.feature.TransactionHistory}</li>
 * </ul>
 *
 * @implSpec An economy with one currency implements {@link #getPlugin()}, {@link #getName()},
 * {@link #getDefaultCurrency()} and {@link #getAccount(UUID)}.
 * @since 1.0.0
 */
public interface EconomyController extends Controller, CurrencyProvider {
    /**
     * Returns the account of a player. This does not load or create anything and works for every player; whether the
     * account exists is told by {@link Account#exists()} and the results of its transactions.
     *
     * @param owner the unique id of the player
     * @return the account
     * @since 3.0.0
     */
    @Contract(pure = true)
    PlayerAccount getAccount(UUID owner);

    /**
     * Returns the account of a player, like {@link #getAccount(UUID)}.
     *
     * @param player the player
     * @return the account
     * @since 3.0.0
     */
    @Contract(pure = true)
    default PlayerAccount getAccount(final OfflinePlayer player) {
        return getAccount(player.getUniqueId());
    }

    /**
     * Returns every account. This can take long on servers with many players.
     *
     * @return a lazy effect that produces all accounts
     * @implSpec The default implementation asks for the account of every player the server knows. Override it if the
     * provider can list its accounts.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.async(() -> Arrays.stream(getPlugin().getServer().getOfflinePlayers())
                        .map(this::getAccount)
                        .iterator())
                .flatMap(accounts -> Existing.collect(accounts, new HashSet<>()));
    }
}
