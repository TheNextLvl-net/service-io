package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * What accounts and banks of a Vault economy have in common. Every operation is one step that runs where the caller
 * runs the effect, because Vault does not say which thread an economy expects.
 */
abstract class WrappedBalance extends AbstractAccount {
    protected final Economy economy;

    protected WrappedBalance(final CurrencyProvider provider, final Economy economy) {
        super(provider);
        this.economy = economy;
    }

    /**
     * Returns the account identifier for {@link AccountLocks}.
     */
    protected abstract Object lock();

    protected abstract boolean find();

    protected abstract double balance();

    protected abstract EconomyResponse requestDeposit(double amount);

    protected abstract EconomyResponse requestWithdrawal(double amount);

    @Override
    public final Effect<Boolean> exists() {
        return Effect.of(this::find);
    }

    @Override
    public final boolean canHold(final Currency currency) {
        return currency instanceof WrappedCurrency(final Economy wrapped) && wrapped == economy;
    }

    @Override
    public final <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(economy) ? Optional.of(type.cast(economy)) : Optional.empty();
    }

    @Override
    protected final Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.of(() -> read(currency));
    }

    @Override
    protected final Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return Effect.of(() -> AccountLocks.withLock(economy, lock(), currency, amount, () -> add(amount, currency)));
    }

    @Override
    protected final Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return Effect.of(() -> AccountLocks.withLock(economy, lock(), currency, amount, () -> take(amount, currency)));
    }

    @Override
    protected final Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return Effect.of(() -> AccountLocks.withLock(economy, lock(), currency, balance, () -> {
            final var current = read(currency);
            final var difference = balance.subtract(current);
            final var result = switch (difference.signum()) {
                case 1 -> add(difference, currency);
                case -1 -> take(difference.negate(), currency);
                default -> TransactionResult.success(currency, balance, current);
            };
            return new TransactionResult(result.status(), currency, balance, result.balance(), result.message());
        }));
    }

    protected final BigDecimal read(final Currency currency) {
        return ((WrappedCurrency) currency).toBalance(balance());
    }

    private TransactionResult add(final BigDecimal amount, final Currency currency) {
        if (!isExact(amount, currency)) return TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount);
        final var response = requestDeposit(amount.doubleValue());
        if (response.transactionSuccess()) return success(amount, currency);
        return refused(find() ? Status.FAILURE : Status.ACCOUNT_NOT_FOUND, amount, currency, response);
    }

    /**
     * Checks the balance first, because some economies leave that to their callers and would go below zero.
     */
    private TransactionResult take(final BigDecimal amount, final Currency currency) {
        if (!isExact(amount, currency)) return TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount);
        final var balance = read(currency);
        if (balance.compareTo(amount) < 0) return TransactionResult.refused(
                find() ? Status.INSUFFICIENT_FUNDS : Status.ACCOUNT_NOT_FOUND, currency, amount
        ).withBalance(balance);
        final var response = requestWithdrawal(amount.doubleValue());
        if (response.transactionSuccess()) return success(amount, currency);
        if (!find()) return refused(Status.ACCOUNT_NOT_FOUND, amount, currency, response);
        return refused(Status.FAILURE, amount, currency, response);
    }

    /**
     * Reads the balance again, because some economies answer with a wrong one. The money has already moved, so a
     * balance that cannot be read does not fail the transaction.
     */
    private TransactionResult success(final BigDecimal amount, final Currency currency) {
        final var result = TransactionResult.success(currency, amount);
        try {
            return result.withBalance(read(currency));
        } catch (final RuntimeException e) {
            return result;
        }
    }

    /**
     * Checks that the amount survives as a {@code double}, which has about 16 digits.
     */
    private static boolean isExact(final BigDecimal amount, final Currency currency) {
        final var value = amount.doubleValue();
        return Double.isFinite(value)
                && (currency.getFractionalDigits().isEmpty()
                        || currency.round(BigDecimal.valueOf(value)).compareTo(amount) == 0);
    }

    private static TransactionResult refused(
            final Status status, final BigDecimal amount, final Currency currency, final EconomyResponse response
    ) {
        final var result = TransactionResult.refused(status, currency, amount);
        final var message = response.errorMessage;
        return message == null || message.isBlank() ? result : result.withMessage(message);
    }
}
