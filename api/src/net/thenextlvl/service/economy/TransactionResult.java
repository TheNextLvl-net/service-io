package net.thenextlvl.service.economy;

import net.thenextlvl.service.economy.currency.Currency;
import org.jetbrains.annotations.Contract;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * The outcome of a deposit, a withdrawal, a transfer or a balance change.
 * <p>
 * A refused transaction is a normal result with a {@link Status} that tells why, and it changed nothing. Technical
 * problems, such as an unreachable database, make the effect of the transaction fail instead.
 *
 * @param status   whether the transaction succeeded, and why not if it did not
 * @param currency the currency of the transaction
 * @param amount   the requested amount; for a balance change, the requested balance
 * @param balance  the balance after the transaction, or empty if the provider did not tell
 * @param message  the provider's explanation, or empty if there is none
 * @since 3.0.0
 */
public record TransactionResult(
        Status status,
        Currency currency,
        BigDecimal amount,
        Optional<BigDecimal> balance,
        Optional<String> message
) {
    /**
     * Creates the result of a transaction that succeeded.
     *
     * @param currency the currency of the transaction
     * @param amount   the requested amount or balance
     * @param balance  the balance after the transaction
     * @return the result
     * @since 3.0.0
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    public static TransactionResult success(
            final Currency currency, final BigDecimal amount, final BigDecimal balance
    ) {
        return new TransactionResult(Status.SUCCESS, currency, amount, Optional.of(balance), Optional.empty());
    }

    /**
     * Creates the result of a transaction that succeeded, for providers that do not tell the balance after it.
     *
     * @param currency the currency of the transaction
     * @param amount   the requested amount or balance
     * @return the result
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static TransactionResult success(final Currency currency, final BigDecimal amount) {
        return new TransactionResult(Status.SUCCESS, currency, amount, Optional.empty(), Optional.empty());
    }

    /**
     * Creates the result of a transaction that was refused.
     *
     * @param status   why the transaction was refused
     * @param currency the currency of the transaction
     * @param amount   the requested amount or balance
     * @return the result
     * @throws IllegalArgumentException if the status is {@link Status#SUCCESS}
     * @since 3.0.0
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    public static TransactionResult refused(final Status status, final Currency currency, final BigDecimal amount) {
        if (status == Status.SUCCESS) throw new IllegalArgumentException("A refused transaction cannot be successful");
        return new TransactionResult(status, currency, amount, Optional.empty(), Optional.empty());
    }

    /**
     * Returns this result with the balance after the transaction, which is the unchanged balance if it was refused.
     *
     * @param balance the balance
     * @return a new result
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public TransactionResult withBalance(final BigDecimal balance) {
        return new TransactionResult(status, currency, amount, Optional.of(balance), message);
    }

    /**
     * Returns this result with the provider's explanation.
     *
     * @param message the explanation
     * @return a new result
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public TransactionResult withMessage(final String message) {
        return new TransactionResult(status, currency, amount, balance, Optional.of(message));
    }

    /**
     * Returns whether the transaction succeeded.
     *
     * @return {@code true} if the status is {@link Status#SUCCESS}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public boolean successful() {
        return status == Status.SUCCESS;
    }

    /**
     * Whether a transaction succeeded, and why not if it did not.
     *
     * @since 3.0.0
     */
    public enum Status {
        /**
         * The transaction was completed.
         *
         * @since 3.0.0
         */
        SUCCESS,
        /**
         * The account does not have enough money.
         *
         * @since 3.0.0
         */
        INSUFFICIENT_FUNDS,
        /**
         * The balance would exceed a limit of the account or its currency.
         *
         * @since 3.0.0
         */
        LIMIT_REACHED,
        /**
         * The amount is negative, or the currency cannot represent it.
         *
         * @since 3.0.0
         */
        INVALID_AMOUNT,
        /**
         * The account cannot hold the currency.
         *
         * @since 3.0.0
         */
        CURRENCY_NOT_SUPPORTED,
        /**
         * The account does not exist.
         *
         * @since 3.0.0
         */
        ACCOUNT_NOT_FOUND,
        /**
         * The account is frozen, or the provider or another plugin did not allow the transaction.
         *
         * @since 3.0.0
         */
        DENIED,
        /**
         * The provider refused the transaction without telling why.
         *
         * @since 3.0.0
         */
        FAILURE
    }
}
