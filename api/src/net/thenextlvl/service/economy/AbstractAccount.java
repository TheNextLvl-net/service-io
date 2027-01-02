package net.thenextlvl.service.economy;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.function.Supplier;

/**
 * Base class for accounts, which refuses invalid transactions before they reach the provider.
 * <p>
 * The {@code apply} methods are only called with a currency the account can hold and an amount the currency can
 * represent. Deposits and withdrawals are positive; an amount of zero succeeds without calling the provider.
 * <p>
 * An effect should only fail if the balance did not change, or if that is unknown. Return a
 * {@link TransactionResult#refused refused} result for everything the economy decides.
 *
 * @since 3.0.0
 */
public abstract class AbstractAccount implements Account {
    private final CurrencyProvider currencyProvider;

    /**
     * Creates an account.
     *
     * @param currencyProvider the controller the account belongs to
     * @since 3.0.0
     */
    protected AbstractAccount(final CurrencyProvider currencyProvider) {
        this.currencyProvider = currencyProvider;
    }

    /**
     * Loads the balance.
     *
     * @param currency a currency the account can hold
     * @return a lazy effect that produces the balance, zero if the account does not exist
     * @since 3.0.0
     */
    protected abstract Effect<BigDecimal> loadBalance(Currency currency);

    /**
     * Adds money to the account.
     *
     * @param amount   a positive amount the currency can represent
     * @param currency a currency the account can hold
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    protected abstract Effect<TransactionResult> applyDeposit(BigDecimal amount, Currency currency);

    /**
     * Takes money from the account. It must refuse with {@link Status#INSUFFICIENT_FUNDS} instead of taking less than
     * the amount, also if several withdrawals run at the same time.
     *
     * @param amount   a positive amount the currency can represent
     * @param currency a currency the account can hold
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    protected abstract Effect<TransactionResult> applyWithdraw(BigDecimal amount, Currency currency);

    /**
     * Replaces the balance.
     *
     * @param balance  a balance the currency can represent, which may be negative
     * @param currency a currency the account can hold
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    protected abstract Effect<TransactionResult> applyBalance(BigDecimal balance, Currency currency);

    /**
     * Moves money to another account. Override this if the provider has a transfer of its own that moves exactly the
     * amount, and call this method for targets that transfer does not support.
     *
     * @param target   an account that can hold the currency
     * @param amount   a positive amount the currency can represent
     * @param currency a currency the account can hold
     * @return a lazy effect that produces the result with the balance of this account; it is not interrupted
     * @since 3.0.0
     */
    protected Effect<TransactionResult> applyTransfer(
            final Account target, final BigDecimal amount, final Currency currency
    ) {
        return Transfers.transfer(this, target, amount, currency);
    }

    @Override
    public final CurrencyProvider getCurrencyProvider() {
        return currencyProvider;
    }

    @Override
    public final Effect<BigDecimal> getBalance(final Currency currency) {
        return Effect.defer(() -> canHold(currency) ? loadBalance(currency) : Effect.succeed(BigDecimal.ZERO));
    }

    @Override
    public final Effect<TransactionResult> deposit(final BigDecimal amount, final Currency currency) {
        return transaction(amount, currency, () -> applyDeposit(amount, currency));
    }

    @Override
    public final Effect<TransactionResult> withdraw(final BigDecimal amount, final Currency currency) {
        return transaction(amount, currency, () -> applyWithdraw(amount, currency));
    }

    @Override
    public final Effect<TransactionResult> setBalance(final BigDecimal balance, final Currency currency) {
        return Effect.defer(() -> {
            final var refusal = refusal(balance, currency);
            return refusal != null ? Effect.succeed(refusal) : applyBalance(balance, currency);
        });
    }

    @Override
    public final Effect<TransactionResult> transfer(
            final Account target, final BigDecimal amount, final Currency currency
    ) {
        return Effect.defer(() -> {
            if (canHold(currency) && !target.canHold(currency))
                return Effect.succeed(TransactionResult.refused(Status.CURRENCY_NOT_SUPPORTED, currency, amount));
            return transaction(amount, currency, () -> equals(target)
                    ? transferToItself(amount, currency)
                    : applyTransfer(target, amount, currency));
        }).uninterruptible();
    }

    private Effect<TransactionResult> transferToItself(final BigDecimal amount, final Currency currency) {
        return loadBalance(currency).map(balance -> balance.compareTo(amount) >= 0
                ? TransactionResult.success(currency, amount, balance)
                : TransactionResult.refused(Status.INSUFFICIENT_FUNDS, currency, amount).withBalance(balance));
    }

    /**
     * Two accounts are equal if they come from the same controller and have the same owner, or the same id for banks.
     */
    @Override
    @Contract("null -> false")
    public final boolean equals(@Nullable final Object other) {
        if (this == other) return true;
        if (!(other instanceof final AbstractAccount account) || getClass() != account.getClass()) return false;
        final var identity = identity();
        return identity != null
                && identity.equals(account.identity())
                && currencyProvider.equals(account.currencyProvider);
    }

    @Override
    public final int hashCode() {
        final var identity = identity();
        return identity != null ? identity.hashCode() : System.identityHashCode(this);
    }

    private @Nullable Object identity() {
        return switch (this) {
            case final PlayerAccount account -> account.getOwner();
            case final Bank bank -> bank.getId();
            default -> null;
        };
    }

    private Effect<TransactionResult> transaction(
            final BigDecimal amount, final Currency currency, final Supplier<Effect<TransactionResult>> action
    ) {
        return Effect.defer(() -> {
            final var refusal = refusal(amount, currency);
            if (refusal != null) return Effect.succeed(refusal);
            if (amount.signum() < 0)
                return Effect.succeed(TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount));
            if (amount.signum() > 0) return action.get();
            return loadBalance(currency).map(balance -> TransactionResult.success(currency, amount, balance));
        });
    }

    private @Nullable TransactionResult refusal(final BigDecimal amount, final Currency currency) {
        if (!canHold(currency)) return TransactionResult.refused(Status.CURRENCY_NOT_SUPPORTED, currency, amount);
        if (currency.round(amount).compareTo(amount) != 0)
            return TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount);
        return null;
    }
}
