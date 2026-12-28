package net.thenextlvl.service.economy.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.economy.currency.Currency;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Supported by economies that rank their accounts by balance.
 *
 * @since 3.0.0
 */
public interface Leaderboard extends Feature {
    /**
     * Returns the richest accounts, the highest balance first. Economies may update their ranking only from time to
     * time.
     *
     * @param currency the currency
     * @param offset   how many accounts to skip
     * @param limit    how many accounts to return at most
     * @return a lazy effect that produces the accounts, none if the economy does not have the currency
     * @throws IllegalArgumentException if the offset or the limit is negative
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable List<RankedAccount>> getTopAccounts(Currency currency, int offset, int limit);

    /**
     * An account of the ranking.
     *
     * @param owner   the unique id of the owner
     * @param balance the balance at the time of the ranking
     * @since 3.0.0
     */
    record RankedAccount(UUID owner, BigDecimal balance) {
    }
}
