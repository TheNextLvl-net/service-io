package net.thenextlvl.service.providers.zessentials;

import fr.maxlego08.essentials.api.economy.Economy;
import fr.maxlego08.essentials.api.economy.EconomyManager;
import fr.maxlego08.essentials.api.user.User;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * The plugin reports success for everything, limits balances silently and changes offline players at some later time.
 * <p>
 * Users in memory are changed on the server thread, where the plugin changes them too and lets other plugins cancel it.
 * Everyone else is changed asynchronously, and the transaction only ends when the new balance is in the database.
 */
@NullMarked
final class ZEssentialsAccount extends AbstractAccount implements PlayerAccount {
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final String REASON = "ServiceIO";

    private final ZEssentialsEconomyController controller;
    private final UUID owner;

    ZEssentialsAccount(final ZEssentialsEconomyController controller, final UUID owner) {
        super(controller);
        this.controller = controller;
        this.owner = owner;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    /**
     * The plugin creates accounts on demand.
     */
    @Override
    public Effect<Boolean> exists() {
        return Effect.succeed(true);
    }

    /**
     * The plugin answers zero for offline players it knows nothing about.
     */
    @Override
    public Optional<BigDecimal> getCachedBalance(final Currency currency) {
        return currency.unwrap(Economy.class).flatMap(economy -> {
            final var user = controller.storage().getUser(owner);
            if (user != null) return Optional.ofNullable(user.getBalances().get(economy.getName()));
            final var player = controller.getPlugin().getServer().getOfflinePlayer(owner);
            return Optional.of(controller.manager().getBalance(player, economy))
                    .filter(balance -> balance.signum() != 0);
        });
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.ofNullable(controller.storage().getUser(owner)).filter(type::isInstance).map(type::cast);
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(() -> {
            final var economy = require(currency);
            return load(economy).getBalance(economy);
        });
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return transact(new Transaction(amount, currency, Status.LIMIT_REACHED) {
            @Override
            BigDecimal target(final BigDecimal balance) {
                return balance.add(amount);
            }

            @Override
            void apply(final EconomyManager manager, final Economy economy) {
                manager.deposit(owner, economy, amount, REASON);
            }
        });
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return transact(new Transaction(amount, currency, Status.INSUFFICIENT_FUNDS) {
            @Override
            BigDecimal target(final BigDecimal balance) {
                return balance.subtract(amount);
            }

            @Override
            void apply(final EconomyManager manager, final Economy economy) {
                manager.withdraw(owner, economy, amount, REASON);
            }
        });
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return transact(new Transaction(balance, currency, Status.LIMIT_REACHED) {
            @Override
            BigDecimal target(final BigDecimal before) {
                return balance;
            }

            @Override
            void apply(final EconomyManager manager, final Economy economy) {
                manager.set(owner, economy, balance, REASON);
            }
        });
    }

    /**
     * Starts over if the player joined or left in between.
     */
    private Effect<TransactionResult> transact(final Transaction transaction) {
        return Effect.async(() -> load(require(transaction.currency)))
                .andThen(Effect.sync(() -> changeLoaded(transaction)))
                .flatMap(loaded -> loaded.isPresent() ? Effect.succeed(loaded)
                        : Effect.async(() -> changeStored(transaction)))
                .flatMap(result -> result.isPresent() ? Effect.succeed(result.get()) : transact(transaction));
    }

    private Optional<TransactionResult> changeLoaded(final Transaction transaction) {
        final var user = controller.storage().getUser(owner);
        if (user == null) return Optional.empty();

        final var economy = require(transaction.currency);
        final var before = user.getBalance(economy);
        final var target = transaction.target(before);
        final var refusal = transaction.refuse(economy, before, target);
        if (refusal != null) return Optional.of(refusal);

        transaction.apply(controller.manager(), economy);

        final var after = user.getBalance(economy);
        if (after.compareTo(target) == 0) return Optional.of(transaction.success(after));
        if (after.compareTo(before) == 0) return Optional.of(transaction.refused(Status.DENIED, after));
        throw new IllegalStateException("Another plugin changed a transaction of " + owner + ": the balance is "
                + after.toPlainString() + " instead of " + target.toPlainString() + " " + economy.getName());
    }

    private Optional<TransactionResult> changeStored(final Transaction transaction) throws InterruptedException {
        final var lock = controller.lock(owner);
        lock.lockInterruptibly();
        try {
            if (controller.storage().getUser(owner) != null) return Optional.empty();

            final var economy = require(transaction.currency);
            final var before = stored(economy);
            final var target = transaction.target(before);
            final var refusal = transaction.refuse(economy, before, target);
            if (refusal != null) return Optional.of(refusal);
            if (before.compareTo(target) == 0) return Optional.of(transaction.success(before));

            transaction.apply(controller.manager(), economy);

            if (waitUntil(() -> stored(economy).compareTo(target) == 0))
                return Optional.of(transaction.success(target));
            throw new IllegalStateException("The balance of " + owner + " did not become " + target.toPlainString()
                    + " " + economy.getName() + " in time, the transaction may still be completed");
        } finally {
            lock.unlock();
        }
    }

    private BigDecimal stored(final Economy economy) {
        return controller.storage().updateUserMoney(owner).getBalance(economy);
    }

    /**
     * Returns the user in memory, or a copy from the storage.
     * <p>
     * The database storage adds joining players to the memory before their balances are loaded, so this waits for a
     * balance that is stored but not in memory. The JSON storage loads at once and must not load a user in memory
     * again, that would revert changes which are not saved yet.
     */
    private User load(final Economy economy) throws InterruptedException {
        final var storage = controller.storage();
        final var user = storage.getUser(owner);
        if (user == null) return storage.updateUserMoney(owner);
        if (!controller.isDatabase() || user.getBalances().containsKey(economy.getName())) return user;

        final var stored = storage.updateUserMoney(owner);
        if (!stored.getBalances().containsKey(economy.getName())) return user;
        if (waitUntil(() -> user.getBalances().containsKey(economy.getName()))) return user;
        throw new IllegalStateException("The balances of " + owner + " were not loaded in time");
    }

    private static boolean waitUntil(final BooleanSupplier condition) throws InterruptedException {
        final var deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() - deadline >= 0) return false;
            Thread.sleep(20);
        }
        return true;
    }

    private static Economy require(final Currency currency) {
        return ((ZEssentialsCurrency) currency).require();
    }

    private abstract static class Transaction {
        private final BigDecimal amount;
        private final Currency currency;
        private final Status belowMinimum;

        private Transaction(final BigDecimal amount, final Currency currency, final Status belowMinimum) {
            this.amount = amount;
            this.currency = currency;
            this.belowMinimum = belowMinimum;
        }

        abstract BigDecimal target(BigDecimal balance);

        abstract void apply(EconomyManager manager, Economy economy);

        /**
         * The minimum of the default configuration is far below zero, and the plugin leaves it to its callers whether
         * a player has enough money.
         */
        private @Nullable TransactionResult refuse(final Economy economy, final BigDecimal before, final BigDecimal target) {
            if (belowMinimum == Status.INSUFFICIENT_FUNDS && target.signum() < 0) return refused(belowMinimum, before);
            if (target.compareTo(economy.getMinValue()) < 0) return refused(belowMinimum, before);
            if (target.compareTo(economy.getMaxValue()) > 0) return refused(Status.LIMIT_REACHED, before);
            return null;
        }

        private TransactionResult refused(final Status status, final BigDecimal balance) {
            return TransactionResult.refused(status, currency, amount).withBalance(balance);
        }

        private TransactionResult success(final BigDecimal balance) {
            return TransactionResult.success(currency, amount, balance);
        }
    }
}
