package net.thenextlvl.service.providers.excellenteconomy;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import su.nightexpress.excellenteconomy.api.currency.ExcellentCurrency;
import su.nightexpress.excellenteconomy.api.currency.operation.NotificationTarget;
import su.nightexpress.excellenteconomy.api.currency.operation.OperationContext;
import su.nightexpress.excellenteconomy.api.currency.operation.OperationResult;
import su.nightexpress.excellenteconomy.currency.CurrencyManager;
import su.nightexpress.excellenteconomy.user.CoinsUser;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * The plugin reports success for withdrawals that exceed the balance and for changes another plugin cancelled, so
 * transactions are checked before and compared afterwards. The lock only covers transactions made through ServiceIO.
 * <p>
 * Offline players are saved right away, because the plugin forgets changes it did not save before its cache expired.
 */
@NullMarked
final class ExcellentEconomyAccount extends AbstractAccount implements PlayerAccount {
    private final ExcellentEconomyController controller;
    private final UUID owner;

    ExcellentEconomyAccount(final ExcellentEconomyController controller, final UUID owner) {
        super(controller);
        this.controller = controller;
        this.owner = owner;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.async(() -> controller.api().userManager().getOrFetch(owner).isPresent());
    }

    @Override
    public Optional<BigDecimal> getCachedBalance(final Currency currency) {
        return controller.findApi()
                .flatMap(api -> api.getCachedUserData(owner))
                .flatMap(user -> currency.unwrap(ExcellentCurrency.class).map(user::getBalance))
                .map(BigDecimal::valueOf);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return controller.findApi().flatMap(api -> api.getCachedUserData(owner))
                .filter(type::isInstance).map(type::cast);
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(() -> controller.api().userManager().getOrFetch(owner)
                .map(user -> BigDecimal.valueOf(user.getBalance(require(currency))))
                .orElse(BigDecimal.ZERO));
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return transact(amount, currency, new Operation() {
            @Override
            public @Nullable Status refuse(final ExcellentCurrency currency, final double before, final double value) {
                if (before + value == before) return Status.INVALID_AMOUNT;
                return currency.isUnderLimit(before + value) ? null : Status.LIMIT_REACHED;
            }

            @Override
            public OperationResult apply(
                    final CurrencyManager manager, final OperationContext context, final CoinsUser user,
                    final ExcellentCurrency currency, final double value
            ) {
                return manager.give(context, user, currency, value);
            }
        });
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return transact(amount, currency, new Operation() {
            @Override
            public @Nullable Status refuse(final ExcellentCurrency currency, final double before, final double value) {
                if (before < value) return Status.INSUFFICIENT_FUNDS;
                return before - value == before ? Status.INVALID_AMOUNT : null;
            }

            @Override
            public OperationResult apply(
                    final CurrencyManager manager, final OperationContext context, final CoinsUser user,
                    final ExcellentCurrency currency, final double value
            ) {
                final var before = user.getBalance(currency);
                final var result = manager.remove(context, user, currency, value);
                if (result.success() && before != value && user.getBalance(currency) == 0)
                    throw new IllegalStateException("The balance of " + owner + " was changed during a withdrawal of "
                            + value + " " + currency.getId() + ", which may have taken less than that");
                return result;
            }
        });
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return transact(balance, currency, new Operation() {
            @Override
            public @Nullable Status refuse(final ExcellentCurrency currency, final double before, final double value) {
                if (value < 0) return Status.INVALID_AMOUNT;
                return currency.isUnderLimit(value) ? null : Status.LIMIT_REACHED;
            }

            @Override
            public OperationResult apply(
                    final CurrencyManager manager, final OperationContext context, final CoinsUser user,
                    final ExcellentCurrency currency, final double value
            ) {
                return manager.set(context, user, currency, value);
            }

            @Override
            public boolean unchanged(final double before, final double after, final double value) {
                return before == after && after != value;
            }
        });
    }

    private Effect<TransactionResult> transact(final BigDecimal amount, final Currency currency, final Operation operation) {
        return Effect.async(() -> {
            final var value = amount.doubleValue();
            if (!Double.isFinite(value) || BigDecimal.valueOf(value).compareTo(amount) != 0)
                return TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount);

            final var lock = controller.lock(owner);
            lock.lock();
            try {
                return transact(amount, value, currency, operation);
            } finally {
                lock.unlock();
            }
        });
    }

    private TransactionResult transact(
            final BigDecimal amount, final double value, final Currency currency, final Operation operation
    ) {
        final var api = controller.api();
        final var nativeCurrency = require(currency);

        final var user = api.userManager().getOrFetch(owner).orElse(null);
        if (user == null) return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);

        final var before = user.getBalance(nativeCurrency);
        final var refusal = operation.refuse(nativeCurrency, before, value);
        if (refusal != null)
            return TransactionResult.refused(refusal, currency, amount).withBalance(BigDecimal.valueOf(before));
        if (!api.canPerformOperations()) return TransactionResult.refused(Status.DENIED, currency, amount)
                .withMessage("Operations are currently disabled");

        final var context = OperationContext.custom("ServiceIO").silentFor(
                NotificationTarget.USER, NotificationTarget.EXECUTOR, NotificationTarget.CONSOLE_LOGGER);
        final var result = operation.apply(api.currencyManager(), context, user, nativeCurrency, value);
        if (!result.success()) return TransactionResult.refused(Status.FAILURE, currency, amount);

        final var after = user.getBalance(nativeCurrency);
        if (operation.unchanged(before, after, value))
            return TransactionResult.refused(Status.DENIED, currency, amount).withBalance(BigDecimal.valueOf(after));
        if (!user.isOnline()) api.userManager().getDataAccessor().update(user);
        return TransactionResult.success(currency, amount, BigDecimal.valueOf(after));
    }

    private static ExcellentCurrency require(final Currency currency) {
        return ((ExcellentEconomyCurrency) currency).require();
    }

    private interface Operation {
        @Nullable Status refuse(ExcellentCurrency currency, double before, double value);

        OperationResult apply(
                CurrencyManager manager, OperationContext context, CoinsUser user, ExcellentCurrency currency, double value
        );

        default boolean unchanged(final double before, final double after, final double value) {
            return before == after;
        }
    }
}
