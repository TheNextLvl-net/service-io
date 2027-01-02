package net.thenextlvl.service.providers.totaleconomy;

import com.ericgrandt.totaleconomy.api.exception.AccountNotFoundException;
import com.ericgrandt.totaleconomy.api.exception.CurrencyNotFoundException;
import com.ericgrandt.totaleconomy.api.exception.DatabaseException;
import com.ericgrandt.totaleconomy.api.exception.InsufficientFundsException;
import com.ericgrandt.totaleconomy.api.service.EconomyService;
import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The accounts of a player in all currencies of TotalEconomy.
 * <p>
 * Withdrawals check the balance in the statement that changes it, so transactions need no lock.
 */
@NullMarked
final class TotalEconomyAccount extends AbstractAccount implements PlayerAccount {
    private final EconomyService<?> service;
    private final UUID owner;

    TotalEconomyAccount(final TotalEconomyController controller, final EconomyService<?> service, final UUID owner) {
        super(controller);
        this.service = service;
        this.owner = owner;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.async(this::isPresent);
    }

    /**
     * Queries the database for an account in any currency.
     */
    boolean isPresent() {
        return service.getSupportedCurrencies().keySet().stream().anyMatch(code -> findBalance(code).isPresent());
    }

    /**
     * Creates the missing accounts and returns whether there was none before.
     */
    boolean create() {
        final var codes = List.copyOf(service.getSupportedCurrencies().keySet());
        final var missing = codes.stream().filter(code -> findBalance(code).isEmpty()).toList();
        missing.forEach(code -> service.createAccount(owner, code));
        return !missing.isEmpty() && missing.size() == codes.size();
    }

    private Optional<BigDecimal> findBalance(final String code) {
        try {
            return Optional.of(service.getAccountBalance(owner, code).balance());
        } catch (final AccountNotFoundException e) {
            return Optional.empty();
        }
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(() -> findBalance(currency.getName()).orElse(BigDecimal.ZERO));
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return Effect.async(() -> attempt(amount, currency, () -> {
            try {
                final var result = service.deposit(owner, currency.getName(), amount);
                if (result.amount().compareTo(amount) == 0)
                    return TransactionResult.success(currency, amount, result.balance());
                return TransactionResult.refused(Status.FAILURE, currency, amount).withBalance(result.balance());
            } catch (final DatabaseException e) {
                if (!exceedsLimit(amount, currency)) throw e;
                return TransactionResult.refused(Status.LIMIT_REACHED, currency, amount);
            }
        }));
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return Effect.async(() -> attempt(amount, currency, () -> {
            final var result = service.withdraw(owner, currency.getName(), amount);
            return TransactionResult.success(currency, amount, result.balance());
        }));
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        if (balance.signum() < 0 || balance.compareTo(TotalEconomyCurrency.MAX_BALANCE) > 0)
            return Effect.succeed(TransactionResult.refused(Status.LIMIT_REACHED, currency, balance));
        return Effect.async(() -> attempt(balance, currency, () -> {
            final var result = service.setBalance(owner, currency.getName(), balance);
            if (result.balance().compareTo(balance) == 0)
                return TransactionResult.success(currency, balance, result.balance());
            return TransactionResult.refused(Status.FAILURE, currency, balance).withBalance(result.balance());
        }));
    }

    /**
     * Uses the transfer of TotalEconomy between two of its accounts, which is a single database transaction. It does
     * not tell the new balance. Everything it does not validate is left to the default implementation.
     */
    @Override
    protected Effect<TransactionResult> applyTransfer(
            final Account target, final BigDecimal amount, final Currency currency
    ) {
        if (!(target instanceof final TotalEconomyAccount other)
                || other.service != service
                || other.owner.equals(owner))
            return super.applyTransfer(target, amount, currency);
        return Effect.async(() -> attempt(amount, currency, () -> {
            try {
                service.transfer(owner, other.owner, currency.getName(), amount);
                return TransactionResult.success(currency, amount);
            } catch (final DatabaseException e) {
                if (!other.exceedsLimit(amount, currency)) throw e;
                return TransactionResult.refused(Status.LIMIT_REACHED, currency, amount);
            }
        }));
    }

    /**
     * Tells whether the database refused a deposit because the balance would have been too high for its column.
     */
    private boolean exceedsLimit(final BigDecimal amount, final Currency currency) {
        return findBalance(currency.getName())
                .orElse(BigDecimal.ZERO)
                .add(amount)
                .compareTo(TotalEconomyCurrency.MAX_BALANCE) > 0;
    }

    private static TransactionResult attempt(
            final BigDecimal amount, final Currency currency, final Supplier<TransactionResult> transaction
    ) {
        try {
            return transaction.get();
        } catch (final InsufficientFundsException e) {
            return TransactionResult.refused(Status.INSUFFICIENT_FUNDS, currency, amount);
        } catch (final AccountNotFoundException e) {
            return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
        } catch (final CurrencyNotFoundException e) {
            return TransactionResult.refused(Status.CURRENCY_NOT_SUPPORTED, currency, amount);
        }
    }
}
