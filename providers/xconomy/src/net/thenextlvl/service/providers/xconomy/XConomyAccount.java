package net.thenextlvl.service.providers.xconomy;

import dev.nonswag.effect.Effect;
import me.yic.xconomy.AdapterManager;
import me.yic.xconomy.XConomyLoad;
import me.yic.xconomy.data.BalanceMutationResult;
import me.yic.xconomy.data.DataCon;
import me.yic.xconomy.data.DataFormat;
import me.yic.xconomy.data.caches.Cache;
import me.yic.xconomy.data.syncdata.PlayerData;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * An account of XConomy, which changes balances in its database before it answers.
 * <p>
 * Withdrawals check the balance in the statement that changes it, so transactions need no lock.
 */
@NullMarked
final class XConomyAccount extends AbstractAccount implements PlayerAccount {
    private static final String TYPE = "PLUGIN_API";
    private static final String SOURCE = "ServiceIO";

    private final UUID owner;

    XConomyAccount(final XConomyEconomyController controller, final UUID owner) {
        super(controller);
        this.owner = owner;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.async(() -> DataCon.getPlayerData(owner) != null);
    }

    @Override
    public Optional<BigDecimal> getCachedBalance(final Currency currency) {
        if (!canHold(currency) || XConomyLoad.Config.DISABLE_CACHE || !Cache.CacheContainsKey(owner))
            return Optional.empty();
        return Optional.ofNullable(Cache.getDataFromCache(owner)).map(data -> balance(data, currency));
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(() -> {
            final var data = DataCon.getPlayerData(owner);
            return data != null ? balance(data, currency) : BigDecimal.ZERO;
        });
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return change(amount, currency, true);
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return change(amount, currency, false);
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return change(balance, currency, null);
    }

    /**
     * Uses the transfer of XConomy between two of its accounts, which is a single database transaction. XConomy records
     * it like a payment between the players, but without its tax.
     */
    @Override
    protected Effect<TransactionResult> applyTransfer(
            final Account target, final BigDecimal amount, final Currency currency
    ) {
        if (!(target instanceof final XConomyAccount other)) return super.applyTransfer(target, amount, currency);
        return Effect.defer(() -> Effect.async(() -> Optional.ofNullable(transfer(other, amount, currency))))
                .flatMap(result -> result.map(Effect::succeed)
                        .orElseGet(() -> super.applyTransfer(target, amount, currency)));
    }

    /**
     * Returns nothing if both players share an account, which XConomy allows if it is configured to link their ids.
     */
    private @Nullable TransactionResult transfer(
            final XConomyAccount other, final BigDecimal amount, final Currency currency
    ) {
        if (AdapterManager.BanModiftyBalance()) return TransactionResult.refused(Status.DENIED, currency, amount);
        final var sender = DataCon.getPlayerData(owner);
        final var receiver = DataCon.getPlayerData(other.owner);
        if (sender == null || receiver == null)
            return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
        if (sender.getUniqueId().equals(receiver.getUniqueId())) return null;
        final var refusal = refusal(sender, amount, currency, false);
        if (refusal != null) return TransactionResult.refused(refusal, currency, amount);
        final var refusedDeposit = refusal(receiver, amount, currency, true);
        if (refusedDeposit != null) return TransactionResult.refused(refusedDeposit, currency, amount);
        final var result = DataCon.transferPlayerData(
                sender.getUniqueId(), receiver.getUniqueId(), amount, amount, SOURCE
        );
        return result(result.getStatus(), result.getSenderBalance(), amount, currency);
    }

    /**
     * Changes the balance.
     *
     * @param deposit whether to add or to take the amount, or {@code null} to replace the balance
     */
    private Effect<TransactionResult> change(
            final BigDecimal amount, final Currency currency, final @Nullable Boolean deposit
    ) {
        return Effect.async(() -> {
            if (AdapterManager.BanModiftyBalance()) return TransactionResult.refused(Status.DENIED, currency, amount);
            final var data = DataCon.getPlayerData(owner);
            if (data == null) return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
            final var refusal = refusal(data, amount, currency, deposit);
            if (refusal != null) return TransactionResult.refused(refusal, currency, amount);
            final var result = DataCon.changePlayerData(TYPE, data.getUniqueId(), amount, deposit, SOURCE, null);
            return result(result.getStatus(), result.getBalance(), amount, currency);
        });
    }

    /**
     * Checks what XConomy leaves to its callers: the limits, and whether the database, which stores balances as
     * doubles, can represent the new balance. Whether there is enough money is only decided by the database.
     */
    private static @Nullable Status refusal(
            final PlayerData data, final BigDecimal amount, final Currency currency, final @Nullable Boolean deposit
    ) {
        final var before = deposit != null ? balance(data, currency) : BigDecimal.ZERO;
        final var change = Boolean.FALSE.equals(deposit) ? amount.negate() : amount;
        final var after = before.add(change);
        if (deposit == null && amount.signum() < 0) return Status.LIMIT_REACHED;
        if (!Boolean.FALSE.equals(deposit) && DataFormat.isMAX(after)) return Status.LIMIT_REACHED;
        final var stored = BigDecimal.valueOf(before.doubleValue() + change.doubleValue());
        return currency.round(stored).compareTo(after) != 0 ? Status.INVALID_AMOUNT : null;
    }

    private static TransactionResult result(
            final BalanceMutationResult.Status status, final BigDecimal balance,
            final BigDecimal amount, final Currency currency
    ) {
        return switch (status) {
            case SUCCESS -> TransactionResult.success(currency, amount, currency.round(balance));
            case NOT_FOUND -> TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
            case INSUFFICIENT_FUNDS -> TransactionResult.refused(Status.INSUFFICIENT_FUNDS, currency, amount)
                    .withBalance(currency.round(balance));
            case MAX_BALANCE -> TransactionResult.refused(Status.LIMIT_REACHED, currency, amount);
            case DATABASE_ERROR -> throw new IllegalStateException(
                    "XConomy could not save the transaction, see its error in the log"
            );
        };
    }

    /**
     * Returns the balance without the error of the double it is stored as, such as 0.30000000000000004.
     */
    static BigDecimal balance(final PlayerData data, final Currency currency) {
        return currency.round(data.getBalance());
    }
}
