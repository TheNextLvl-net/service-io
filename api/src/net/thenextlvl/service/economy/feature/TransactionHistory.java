package net.thenextlvl.service.economy.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.economy.currency.Currency;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Supported by economies that record transactions.
 *
 * @since 3.0.0
 */
public interface TransactionHistory extends Feature {
    /**
     * Returns the latest transactions of an account in every currency, the newest first.
     *
     * @param owner the unique id of the owner
     * @param limit how many transactions to return at most
     * @return a lazy effect that produces the transactions
     * @throws IllegalArgumentException if the limit is negative
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable List<HistoryEntry>> getTransactions(UUID owner, int limit);

    /**
     * A recorded transaction, seen from the account it was requested for.
     *
     * @param time         when it happened
     * @param currency     the currency
     * @param change       how much the balance changed, negative if the account lost money
     * @param counterparty the owner of the other account of a transfer, or empty if there is none
     * @param reason       the recorded reason or kind of transaction, or empty if there is none
     * @since 3.0.0
     */
    record HistoryEntry(
            Instant time, Currency currency, BigDecimal change,
            Optional<UUID> counterparty, Optional<String> reason
    ) {
    }
}
