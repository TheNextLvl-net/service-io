package net.thenextlvl.service.providers.rediseconomy;

import dev.unnm3d.rediseconomy.currency.Currency;
import net.milkbowl.vault.economy.EconomyResponse;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Balances are in memory and RedisEconomy sends changes to Redis on its own threads, so nothing here waits for Redis.
 * RedisEconomy reads and writes a balance in separate steps; the lock only covers transactions made through ServiceIO.
 */
@NullMarked
final class RedisAccount extends AbstractAccount implements PlayerAccount {
    private static final String REASON = "ServiceIO";

    private final RedisEconomyController controller;
    private final UUID owner;

    RedisAccount(final RedisEconomyController controller, final UUID owner) {
        super(controller);
        this.controller = controller;
        this.owner = owner;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public boolean canHold(final net.thenextlvl.service.economy.currency.Currency currency) {
        return RedisCurrency.find(currency).isPresent();
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.of(() -> controller.api().getCurrencies().stream().anyMatch(currency -> currency.hasAccount(owner)));
    }

    @Override
    public Optional<BigDecimal> getCachedBalance(final net.thenextlvl.service.economy.currency.Currency currency) {
        return RedisCurrency.find(currency)
                .filter(redis -> redis.hasAccount(owner))
                .map(redis -> BigDecimal.valueOf(redis.getBalance(owner)));
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final net.thenextlvl.service.economy.currency.Currency currency) {
        return Effect.of(() -> BigDecimal.valueOf(require(currency).getBalance(owner)));
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(
            final BigDecimal amount, final net.thenextlvl.service.economy.currency.Currency currency
    ) {
        return transact(amount, currency, (redis, value, name) -> {
            final var balance = redis.getBalance(owner);
            if (isLost(redis, balance, value)) return refused(Status.INVALID_AMOUNT);
            if (balance + value > redis.getPlayerMaxBalance(owner)) return refused(Status.LIMIT_REACHED);
            return new Outcome(null, redis.depositPlayer(owner, name, value, REASON));
        });
    }

    /**
     * RedisEconomy can be configured to tax withdrawals. The tax is taken on top of the amount.
     */
    @Override
    protected Effect<TransactionResult> applyWithdraw(
            final BigDecimal amount, final net.thenextlvl.service.economy.currency.Currency currency
    ) {
        return transact(amount, currency, (redis, value, name) -> {
            final var balance = redis.getBalance(owner);
            final var charge = value + tax(redis, value);
            if (balance < charge) return refused(Status.INSUFFICIENT_FUNDS);
            if (isLost(redis, balance, -charge)) return refused(Status.INVALID_AMOUNT);
            return new Outcome(null, redis.withdrawPlayer(owner, name, value, REASON));
        });
    }

    @Override
    protected Effect<TransactionResult> applyBalance(
            final BigDecimal balance, final net.thenextlvl.service.economy.currency.Currency currency
    ) {
        return transact(balance, currency, (redis, value, name) -> value > redis.getPlayerMaxBalance(owner)
                ? refused(Status.LIMIT_REACHED)
                : new Outcome(null, redis.setPlayerBalance(owner, name, value)));
    }

    /**
     * {@inheritDoc}
     * <p>
     * The transfer of RedisEconomy writes the balance of the receiver to the sender, so this never uses it. If a
     * taxed withdrawal is refunded, the tax is refunded too.
     */
    @Override
    protected Effect<TransactionResult> applyTransfer(
            final Account target, final BigDecimal amount, final net.thenextlvl.service.economy.currency.Currency currency
    ) {
        return Effect.<TransactionResult>defer(() -> {
            final var tax = RedisCurrency.find(currency).map(redis -> tax(redis, amount.doubleValue())).orElse(0d);
            if (tax == 0) return super.applyTransfer(target, amount, currency);
            return withdraw(amount, currency).flatMap(withdrawn -> {
                if (!withdrawn.successful()) return Effect.succeed(withdrawn);
                return target.deposit(amount, currency)
                        .catchAll(problem -> refund(amount, tax, currency).andThen(Effect.fail(problem)))
                        .flatMap(deposited -> deposited.successful() ? Effect.succeed(withdrawn)
                                : refund(amount, tax, currency).map(balance -> new TransactionResult(
                                        deposited.status(), currency, amount, Optional.of(balance), deposited.message())));
            });
        });
    }

    private Effect<BigDecimal> refund(
            final BigDecimal amount, final double tax, final net.thenextlvl.service.economy.currency.Currency currency
    ) {
        return Effect.of(() -> {
            final var redis = require(currency);
            final var name = controller.findName(owner);
            synchronized (controller.lock(owner)) {
                final var response = redis.depositPlayer(owner, name, amount.doubleValue() + tax, REASON + " refund");
                if (!response.transactionSuccess())
                    throw new IllegalStateException("A transfer was refused by its target and "
                            + amount.toPlainString() + " " + currency.getName() + " could not be refunded: " + response.errorMessage);
                return BigDecimal.valueOf(response.balance);
            }
        });
    }

    private Effect<TransactionResult> transact(
            final BigDecimal amount, final net.thenextlvl.service.economy.currency.Currency currency, final Operation operation
    ) {
        return Effect.of(() -> {
            final var value = amount.doubleValue();
            if (!Double.isFinite(value) || BigDecimal.valueOf(value).compareTo(amount) != 0)
                return TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount);
            final var redis = require(currency);
            final var name = controller.findName(owner);
            synchronized (controller.lock(owner)) {
                if (!redis.hasAccount(owner))
                    return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
                final var outcome = operation.apply(redis, value, name);
                if (outcome.refusal() != null) return TransactionResult.refused(outcome.refusal(), currency, amount);
                final var response = outcome.response();
                if (response == null || !response.transactionSuccess()) {
                    final var refusal = TransactionResult.refused(Status.FAILURE, currency, amount);
                    return response == null || response.errorMessage == null ? refusal : refusal.withMessage(response.errorMessage);
                }
                return TransactionResult.success(currency, amount, BigDecimal.valueOf(response.balance));
            }
        });
    }

    private static Currency require(final net.thenextlvl.service.economy.currency.Currency currency) {
        return RedisCurrency.find(currency).orElseThrow(() ->
                new IllegalStateException("The currency " + currency.getName() + " no longer exists"));
    }

    private static double tax(final Currency currency, final double amount) {
        return currency.isTaxOnlyPay() ? 0 : amount * currency.getTransactionTax();
    }

    /**
     * Checks whether a balance is so high that a double cannot hold the change to the smallest unit of the currency.
     */
    private static boolean isLost(final Currency currency, final double balance, final double change) {
        final var after = balance + change;
        if (!Double.isFinite(after)) return true;
        final var error = BigDecimal.valueOf(balance).add(BigDecimal.valueOf(change)).subtract(BigDecimal.valueOf(after)).abs();
        return error.compareTo(BigDecimal.valueOf(5, currency.fractionalDigits() + 1)) >= 0;
    }

    private static Outcome refused(final Status status) {
        return new Outcome(status, null);
    }

    private record Outcome(@Nullable Status refusal, @Nullable EconomyResponse response) {
    }

    @FunctionalInterface
    private interface Operation {
        Outcome apply(Currency currency, double value, @Nullable String name);
    }
}
