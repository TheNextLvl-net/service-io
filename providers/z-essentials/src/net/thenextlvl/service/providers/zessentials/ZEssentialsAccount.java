package net.thenextlvl.service.providers.zessentials;

import dev.nonswag.effect.Effect;
import fr.maxlego08.essentials.api.economy.Economy;
import fr.maxlego08.essentials.api.user.User;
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
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * The plugin reports success for everything, limits balances silently and changes offline players at some later time.
 * <p>
 * Users in memory are changed on the server thread, where the plugin changes them too and lets other plugins cancel it.
 * Everyone else is changed asynchronously, and the transaction only ends when the new balance is in the database.
 */
@NullMarked
final class ZEssentialsAccount extends AbstractAccount implements PlayerAccount {
    private static final Duration INTERVAL = Duration.ofMillis(20);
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
        return Effect.defer(() -> {
            final var economy = require(currency);
            return load(economy).map(user -> user.getBalance(economy));
        });
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return transact(new Transaction(amount, currency, Status.LIMIT_REACHED, balance -> balance.add(amount),
                economy -> controller.manager().deposit(owner, economy, amount, REASON)));
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return transact(new Transaction(amount, currency, Status.INSUFFICIENT_FUNDS,
                balance -> balance.subtract(amount),
                economy -> controller.manager().withdraw(owner, economy, amount, REASON)));
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return transact(new Transaction(balance, currency, Status.LIMIT_REACHED, before -> balance,
                economy -> controller.manager().set(owner, economy, balance, REASON)));
    }

    /**
     * Starts over if the player joined or left in between.
     */
    private Effect<TransactionResult> transact(final Transaction transaction) {
        return Effect.defer(() -> load(require(transaction.currency())))
                .andThen(Effect.sync(() -> changeLoaded(transaction)))
                .flatMap(loaded -> loaded.isPresent() ? Effect.succeed(loaded) : changeStored(transaction))
                .flatMap(result -> result.map(Effect::succeed).orElseGet(() -> transact(transaction)));
    }

    private Optional<TransactionResult> changeLoaded(final Transaction transaction) {
        final var user = controller.storage().getUser(owner);
        if (user == null) return Optional.empty();

        final var economy = require(transaction.currency());
        final var before = user.getBalance(economy);
        final var target = transaction.target().apply(before);
        final var refusal = transaction.refuse(economy, before, target);
        if (refusal != null) return Optional.of(refusal);

        transaction.request().accept(economy);

        final var after = user.getBalance(economy);
        if (after.compareTo(target) == 0) return Optional.of(transaction.success(after));
        if (after.compareTo(before) == 0) return Optional.of(transaction.refused(Status.DENIED, after));
        throw new IllegalStateException("Another plugin changed a transaction of " + owner + ": the balance is "
                + after.toPlainString() + " instead of " + target.toPlainString() + " " + economy.getName());
    }

    /**
     * The plugin writes the balance at some later time and does not tell when, and until then it reads the old one.
     * So the next transaction of the player only starts when the new balance is in the database.
     */
    private Effect<Optional<TransactionResult>> changeStored(final Transaction transaction) {
        return controller.locks().run(owner, Effect.async(() -> requestChange(transaction))
                .flatMap(Function.identity())
                .uninterruptible());
    }

    private Effect<Optional<TransactionResult>> requestChange(final Transaction transaction) {
        if (controller.storage().getUser(owner) != null) return Effect.succeed(Optional.empty());

        final var economy = require(transaction.currency());
        final var before = stored(economy);
        final var target = transaction.target().apply(before);
        final var refusal = transaction.refuse(economy, before, target);
        if (refusal != null) return Effect.succeed(Optional.of(refusal));
        if (before.compareTo(target) == 0) return Effect.succeed(Optional.of(transaction.success(before)));

        transaction.request().accept(economy);

        return Effect.async(() -> stored(economy))
                .repeatUntil(balance -> balance.compareTo(target) == 0, INTERVAL)
                .timeout(TIMEOUT)
                .mapError(problem -> new IllegalStateException(
                        "The balance of " + owner + " did not become "
                                + target.toPlainString() + " " + economy.getName()
                                + ", the transaction may still be completed",
                        problem
                ))
                .map(balance -> Optional.of(transaction.success(balance)));
    }

    private BigDecimal stored(final Economy economy) {
        return controller.storage().updateUserMoney(owner).getBalance(economy);
    }

    /**
     * Produces the user in memory, or a copy from the storage. The plugin adds joining players to the memory before
     * their balances are loaded, so this waits for them.
     */
    private Effect<User> load(final Economy economy) {
        return Effect.async(() -> find(economy))
                .repeatUntil(Optional::isPresent, INTERVAL)
                .timeout(TIMEOUT)
                .map(Optional::orElseThrow);
    }

    /**
     * The JSON storage loads balances at once and must not load a user in memory again, that would revert changes which
     * are not saved yet.
     */
    private Optional<User> find(final Economy economy) {
        final var storage = controller.storage();
        final var user = storage.getUser(owner);
        if (user == null) return Optional.of(storage.updateUserMoney(owner));
        if (!controller.isDatabase() || user.getBalances().containsKey(economy.getName())) return Optional.of(user);
        final var isStored = storage.updateUserMoney(owner).getBalances().containsKey(economy.getName());
        return isStored ? Optional.empty() : Optional.of(user);
    }

    private static Economy require(final Currency currency) {
        return ((ZEssentialsCurrency) currency).require();
    }

    /**
     * @param belowMinimum why a balance below the minimum is refused
     * @param target       calculates the new balance from the current one
     * @param request      asks the plugin to make the change
     */
    private record Transaction(
            BigDecimal amount, Currency currency, Status belowMinimum,
            UnaryOperator<BigDecimal> target, Consumer<Economy> request
    ) {
        /**
         * The minimum of the default configuration is far below zero, and the plugin leaves it to its callers whether
         * a player has enough money.
         */
        private @Nullable TransactionResult refuse(
                final Economy economy, final BigDecimal before, final BigDecimal target
        ) {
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
