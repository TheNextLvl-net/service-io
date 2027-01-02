package net.thenextlvl.service.providers.theneweconomy;

import dev.nonswag.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import net.tnemc.core.EconomyManager;
import net.tnemc.core.TNECore;
import net.tnemc.core.account.Account;
import net.tnemc.core.account.holdings.modify.HoldingsModifier;
import net.tnemc.core.account.holdings.modify.HoldingsOperation;
import net.tnemc.core.actions.response.GeneralResponse;
import net.tnemc.core.actions.response.HoldingsResponse;
import net.tnemc.core.actions.source.PluginSource;
import net.tnemc.core.currency.CurrencyType;
import net.tnemc.core.transaction.Transaction;
import net.tnemc.core.utils.exceptions.InvalidTransactionException;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;

/**
 * Money in the default region. Virtual currencies are kept in memory. Items and experience of an online player are
 * changed on the thread that owns the player.
 */
@NullMarked
abstract class TNEAccount extends AbstractAccount {
    private static final String SOURCE = "ServiceIO";

    protected final Plugin plugin;
    protected final UUID id;

    TNEAccount(final CurrencyProvider provider, final Plugin plugin, final UUID id) {
        super(provider);
        this.plugin = plugin;
        this.id = id;
    }

    abstract Optional<? extends Account> find();

    @Override
    public boolean canHold(final Currency currency) {
        return TNECurrency.find(currency).isPresent();
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.of(() -> find().isPresent());
    }

    @Override
    public Optional<BigDecimal> getCachedBalance(final Currency currency) {
        return TNECurrency.find(currency).flatMap(tne -> {
            if (!isVirtual(tne)) {
                final var player = findPlayer();
                if (player != null && !plugin.getServer().isOwnedByCurrentRegion(player)) return Optional.empty();
            }
            return find().map(account -> total(account, tne));
        });
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return find().filter(type::isInstance).map(type::cast);
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return withHoldings(currency, () -> {
            final var tne = require(currency);
            return find().map(account -> total(account, tne)).orElse(BigDecimal.ZERO);
        });
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return withHoldings(currency, () -> change("give", amount, amount, currency));
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return withHoldings(currency, () -> change("take", amount.negate(), amount, currency));
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return withHoldings(currency, () -> {
            final var tne = require(currency);
            final var account = find().orElse(null);
            if (account == null) return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, balance);
            if (balance.compareTo(TNECurrency.minimum(tne)) < 0)
                return TransactionResult.refused(Status.LIMIT_REACHED, currency, balance);
            if (isVirtual(tne) && balance.signum() >= 0) {
                final var modifier = new HoldingsModifier(region(), tne.getUid(), balance, HoldingsOperation.SET);
                final var transaction = new Transaction("set").to(account, modifier);
                return process(transaction, currency, balance).orElseGet(() ->
                        TransactionResult.success(currency, balance, total(account, tne)));
            }
            final var before = total(account, tne);
            if (before.compareTo(balance) == 0) return TransactionResult.success(currency, balance, before);
            return change("set", balance.subtract(before), balance, currency);
        });
    }

    /**
     * Moves virtual money in one transaction. A transfer to the same account would create money that way, and players
     * holding items can be on different threads, so these are a withdrawal and a deposit.
     */
    @Override
    protected Effect<TransactionResult> applyTransfer(
            final net.thenextlvl.service.economy.Account target, final BigDecimal amount, final Currency currency
    ) {
        return Effect.defer(() -> {
            final var tne = TNECurrency.find(currency).orElse(null);
            if (tne == null || !isVirtual(tne)
                    || !(target instanceof final TNEAccount other) || other.id.equals(id))
                return super.applyTransfer(target, amount, currency);
            return Effect.of(() -> {
                final var from = find().orElse(null);
                final var to = other.find().orElse(null);
                if (from == null || to == null)
                    return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
                final var modifier = new HoldingsModifier(region(), tne.getUid(), amount);
                final var transaction = new Transaction("transfer").from(from, modifier.counter()).to(to, modifier);
                return process(transaction, currency, amount).orElseGet(() ->
                        TransactionResult.success(currency, amount, total(from, tne)));
            });
        });
    }

    private TransactionResult change(
            final String type, final BigDecimal change, final BigDecimal amount, final Currency currency
    ) throws InvalidTransactionException {
        final var tne = require(currency);
        final var account = find().orElse(null);
        if (account == null) return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
        if (!isRepresentable(account, tne, change))
            return TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount);

        final var before = total(account, tne);
        final var transaction = new Transaction(type).to(account, new HoldingsModifier(region(), tne.getUid(), change));
        final var refusal = process(transaction, currency, amount);
        if (refusal.isPresent()) return refusal.get();

        final var after = total(account, tne);
        if (change.signum() < 0 && account.isPlayer() && !isVirtual(tne)) {
            if (after.compareTo(before) == 0) return TransactionResult.refused(Status.FAILURE, currency, amount);
            if (after.compareTo(before.add(change)) != 0) throw new IllegalStateException(
                    "TheNewEconomy changed the balance of " + id + " from " + before.toPlainString() + " to "
                            + after.toPlainString() + " " + currency.getName() + " instead of by "
                            + change.toPlainString()
            );
        }
        return TransactionResult.success(currency, amount, after);
    }

    /**
     * Processes a transaction and returns its refusal, or empty if it succeeded. The types used here are unknown to
     * TheNewEconomy, which taxes only its own.
     */
    private static Optional<TransactionResult> process(
            final Transaction transaction, final Currency currency, final BigDecimal amount
    ) throws InvalidTransactionException {
        final var result = transaction
                .source(new PluginSource(SOURCE))
                .processor(EconomyManager.baseProcessor())
                .process();
        if (result.isSuccessful()) return Optional.empty();
        final var message = result.getMessage();
        final var refusal = TransactionResult.refused(status(message), currency, amount);
        return Optional.of(message == null || message.isBlank() || message.startsWith("Messages.")
                ? refusal
                : refusal.withMessage(message));
    }

    private static Status status(final @Nullable String message) {
        if (GeneralResponse.FAILED_PLUGIN.response().equals(message)) return Status.DENIED;
        for (final var response : HoldingsResponse.values()) {
            if (!response.response().equals(message)) continue;
            return switch (response) {
                case INSUFFICIENT, INSUFFICIENT_OTHER, MIN_HOLDINGS -> Status.INSUFFICIENT_FUNDS;
                case MAX_HOLDINGS -> Status.LIMIT_REACHED;
                case MIN_DENOM_INCAPABLE -> Status.INVALID_AMOUNT;
                case RESTRICTED, RECEIVE_LOCK, USE_LOCK, DISABLED_REGION -> Status.DENIED;
            };
        }
        return Status.FAILURE;
    }

    /**
     * Checks whether the items or the experience of a player can add up to an amount. TheNewEconomy would drop the
     * remainder without telling.
     */
    private static boolean isRepresentable(
            final Account account, final net.tnemc.core.currency.Currency currency, final BigDecimal amount
    ) {
        if (!account.isPlayer() || isVirtual(currency)) return true;
        if (!currency.type().supportsItems()) return amount.stripTrailingZeros().scale() <= 0;
        final var holdings = account.getHoldings(region(), currency.getUid());
        if (!holdings.isEmpty() && holdings.getFirst().getHandler().equals(EconomyManager.VIRTUAL)) return true;
        final var denominations = currency.getDenominations();
        return !denominations.isEmpty() && amount.remainder(denominations.firstKey()).signum() == 0;
    }

    private <T> Effect<T> withHoldings(final Currency currency, final Callable<T> action) {
        return Effect.defer(() -> {
            final var player = isVirtual(require(currency)) ? null : findPlayer();
            return player != null ? Effect.on(PaperEffects.entity(player), action) : Effect.of(action);
        });
    }

    private @Nullable Player findPlayer() {
        return plugin.getServer().getPlayer(id);
    }

    private static net.tnemc.core.currency.Currency require(final Currency currency) {
        return TNECurrency.find(currency).orElseThrow(() ->
                new IllegalStateException("The currency " + currency.getName() + " no longer exists"));
    }

    static boolean isVirtual(final net.tnemc.core.currency.Currency currency) {
        final CurrencyType type = currency.type();
        return type.supportsVirtual() && !type.supportsItems();
    }

    static BigDecimal total(final Account account, final net.tnemc.core.currency.Currency currency) {
        return account.getHoldingsTotal(region(), currency.getUid());
    }

    static String region() {
        return TNECore.eco().region().defaultRegion();
    }
}
