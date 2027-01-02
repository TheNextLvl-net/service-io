package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Effect;
import dev.nonswag.effect.KeyedLock;
import net.milkbowl.vault2.economy.AsyncEconomy;
import net.milkbowl.vault2.economy.Economy;
import net.milkbowl.vault2.economy.EconomyResponse;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import org.bukkit.Bukkit;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public final class VaultUnlockedAccount extends AbstractAccount implements PlayerAccount {
    private static final KeyedLock<Key> LOCKS = new KeyedLock<>();

    private final Economy economy;
    private final @Nullable AsyncEconomy async;
    private final UUID owner;
    private final String pluginName;

    public VaultUnlockedAccount(
            final CurrencyProvider provider, final Economy economy, final UUID owner, final String pluginName
    ) {
        super(provider);
        this.economy = economy;
        this.async = economy.async().orElse(null);
        this.owner = owner;
        this.pluginName = pluginName;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        if (async != null) return Effect.fromFuture(() -> async.hasAccount(owner));
        return Effect.of(() -> economy.hasAccount(owner));
    }

    @Override
    public boolean canHold(final Currency currency) {
        return currency instanceof VaultUnlockedCurrency(
                final Economy wrapped, final String ignoredName, final String ignoredPlugin
        ) && wrapped == economy;
    }

    /**
     * Answers for online players only, like {@link WrappedAccount#getCachedBalance(Currency)}.
     */
    @Override
    public Optional<BigDecimal> getCachedBalance(final Currency currency) {
        return canHold(currency) && Bukkit.getPlayer(owner) != null ? Optional.of(read(currency)) : Optional.empty();
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(economy) ? Optional.of(type.cast(economy)) : Optional.empty();
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        if (async != null) return read(async, currency);
        return Effect.of(() -> read(currency));
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        if (async != null) return LOCKS.run(key(currency), add(async, amount, currency));
        return Effect.of(() -> AccountLocks.withLock(economy, owner, currency, amount, () -> add(amount, currency)));
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        if (async != null) return LOCKS.run(key(currency), take(async, amount, currency));
        return Effect.of(() -> AccountLocks.withLock(economy, owner, currency, amount, () -> take(amount, currency)));
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        if (async != null) return LOCKS.run(key(currency), set(async, balance, currency));
        return Effect.of(() -> AccountLocks.withLock(economy, owner, currency, balance, () -> {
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

    private Key key(final Currency currency) {
        return new Key(economy, owner, currency);
    }

    private Effect<BigDecimal> read(final AsyncEconomy async, final Currency currency) {
        return Effect.fromFuture(() -> isDefault(currency) ? async.balance(pluginName, owner)
                : async.balance(pluginName, owner, defaultWorld(), currency.getName()));
    }

    private Effect<TransactionResult> add(final AsyncEconomy async, final BigDecimal amount, final Currency currency) {
        return Effect.fromFuture(() -> isDefault(currency) ? async.deposit(pluginName, owner, amount)
                        : async.deposit(pluginName, owner, defaultWorld(), currency.getName(), amount))
                .flatMap(response -> result(async, response, amount, currency));
    }

    /**
     * Checks the balance first, like {@link #take(BigDecimal, Currency)}.
     */
    private Effect<TransactionResult> take(final AsyncEconomy async, final BigDecimal amount, final Currency currency) {
        return read(async, currency).flatMap(balance -> {
            if (balance.compareTo(amount) < 0) return refusal(async, currency)
                    .map(status -> TransactionResult.refused(
                            status == Status.FAILURE ? Status.INSUFFICIENT_FUNDS : status, currency, amount
                    ).withBalance(balance));
            return Effect.fromFuture(() -> isDefault(currency) ? async.withdraw(pluginName, owner, amount)
                            : async.withdraw(pluginName, owner, defaultWorld(), currency.getName(), amount))
                    .flatMap(response -> result(async, response, amount, currency));
        });
    }

    private Effect<TransactionResult> set(final AsyncEconomy async, final BigDecimal balance, final Currency currency) {
        return Effect.fromFuture(() -> isDefault(currency) ? async.set(pluginName, owner, balance)
                        : async.set(pluginName, owner, defaultWorld(), currency.getName(), balance))
                .flatMap(response -> result(async, response, balance, currency));
    }

    private Effect<TransactionResult> result(
            final AsyncEconomy async, final EconomyResponse response, final BigDecimal amount, final Currency currency
    ) {
        if (response.transactionSuccess())
            return Effect.succeed(TransactionResult.success(currency, amount, response.balance));
        return refusal(async, currency).map(status -> refused(status, amount, currency, response));
    }

    private Effect<Status> refusal(final AsyncEconomy async, final Currency currency) {
        return Effect.fromFuture(() -> async.hasAccount(owner)).flatMap(exists -> {
            if (!exists) return Effect.succeed(Status.ACCOUNT_NOT_FOUND);
            return Effect.fromFuture(() -> async.accountSupportsCurrency(pluginName, owner, currency.getName()))
                    .map(supported -> supported ? Status.FAILURE : Status.CURRENCY_NOT_SUPPORTED);
        });
    }

    private BigDecimal read(final Currency currency) {
        if (isDefault(currency)) return economy.balance(pluginName, owner);
        return economy.balance(pluginName, owner, defaultWorld(), currency.getName());
    }

    private TransactionResult add(final BigDecimal amount, final Currency currency) {
        final var response = isDefault(currency)
                ? economy.deposit(pluginName, owner, amount)
                : economy.deposit(pluginName, owner, defaultWorld(), currency.getName(), amount);
        if (response.transactionSuccess()) return TransactionResult.success(currency, amount, response.balance);
        return refused(refusal(currency), amount, currency, response);
    }

    /**
     * Checks the balance first, because some economies leave that to their callers and would go below zero.
     */
    private TransactionResult take(final BigDecimal amount, final Currency currency) {
        final var balance = read(currency);
        if (balance.compareTo(amount) < 0) {
            final var status = refusal(currency);
            return TransactionResult.refused(
                    status == Status.FAILURE ? Status.INSUFFICIENT_FUNDS : status, currency, amount
            ).withBalance(balance);
        }
        final var response = isDefault(currency)
                ? economy.withdraw(pluginName, owner, amount)
                : economy.withdraw(pluginName, owner, defaultWorld(), currency.getName(), amount);
        if (response.transactionSuccess()) return TransactionResult.success(currency, amount, response.balance);
        return refused(refusal(currency), amount, currency, response);
    }

    private Status refusal(final Currency currency) {
        if (!economy.hasAccount(owner)) return Status.ACCOUNT_NOT_FOUND;
        return economy.accountSupportsCurrency(pluginName, owner, currency.getName())
                ? Status.FAILURE
                : Status.CURRENCY_NOT_SUPPORTED;
    }

    private static TransactionResult refused(
            final Status status, final BigDecimal amount, final Currency currency, final EconomyResponse response
    ) {
        final var result = TransactionResult.refused(status, currency, amount);
        final var message = response.errorMessage;
        return message == null || message.isBlank() ? result : result.withMessage(message);
    }

    private static boolean isDefault(final Currency currency) {
        return ((VaultUnlockedCurrency) currency).isDefault();
    }

    /**
     * VaultUnlocked cannot address a currency without a world, so currencies other than the default use the primary
     * world, which VaultUnlocked treats as the default world.
     */
    private static String defaultWorld() {
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        return Bukkit.getWorlds().getFirst().getName();
    }

    /**
     * What a transaction has to be alone with, because it checks the balance before it changes it.
     */
    private record Key(Economy economy, UUID owner, Currency currency) {
    }
}
