package net.thenextlvl.service.economy.bank;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Provides banks. It can be a different plugin than the one that provides the economy.
 * <pre>{@code
 * Services.find(BankController.class).ifPresent(banks ->
 *         banks.getBanks(player).tap(owned -> ...).fork());
 * }</pre>
 * If banks can be created and deleted, the controller supports the feature
 * {@link net.thenextlvl.service.economy.bank.feature.BankManagement}.
 *
 * @since 1.0.0
 */
public interface BankController extends Controller, CurrencyProvider {
    /**
     * Returns the bank with the given id.
     *
     * @param id the {@link Bank#getId() id} of the bank
     * @return a lazy effect that produces the bank, or empty if there is none with that id
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<Bank>> getBank(String id);

    /**
     * Returns every bank.
     *
     * @return a lazy effect that produces all banks
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<Bank>> getBanks();

    /**
     * Returns the banks a player owns or is a member of.
     *
     * @param player the unique id of the player
     * @return a lazy effect that produces the banks of the player
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<Bank>> getBanks(UUID player);

    /**
     * Returns the banks a player owns or is a member of.
     *
     * @param player the player
     * @return a lazy effect that produces the banks of the player
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<@Unmodifiable Set<Bank>> getBanks(final OfflinePlayer player) {
        return getBanks(player.getUniqueId());
    }
}
