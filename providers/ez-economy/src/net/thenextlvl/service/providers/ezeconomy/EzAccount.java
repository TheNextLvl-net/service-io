package net.thenextlvl.service.providers.ezeconomy;

import com.skyblockexp.ezeconomy.api.ledger.LedgerCategory;
import com.skyblockexp.ezeconomy.core.EzEconomyPlugin;
import com.skyblockexp.ezeconomy.service.ledger.LedgerRecorder;
import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Changes go directly to the storage instead of through EzEconomy's Vault implementation, which reports success before
 * a change is saved.
 */
@NullMarked
final class EzAccount extends AbstractAccount implements PlayerAccount {
    private final EzEconomyPlugin plugin;
    private final UUID owner;

    EzAccount(final EzEconomyController controller, final EzEconomyPlugin plugin, final UUID owner) {
        super(controller);
        this.plugin = plugin;
        this.owner = owner;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.succeed(true);
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(() -> BigDecimal.valueOf(EzStorage.get(plugin).getBalance(owner, currency.getName())));
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return change(amount, currency, false);
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return change(amount, currency, true);
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return Effect.async(() -> {
            if (balance.signum() < 0 || !EzStorage.isRepresentable(balance))
                return TransactionResult.refused(Status.INVALID_AMOUNT, currency, balance);
            final var storage = EzStorage.get(plugin);
            final var before = storage.getBalance(owner, currency.getName());
            storage.setBalance(owner, currency.getName(), balance.doubleValue());
            final var result = EzStorage.verifyBalance(
                    storage.getBalance(owner, currency.getName()), balance, currency
            );
            record(balance.subtract(BigDecimal.valueOf(before)), currency);
            return result;
        });
    }

    private Effect<TransactionResult> change(
            final BigDecimal amount, final Currency currency, final boolean withdrawal
    ) {
        return Effect.async(() -> {
            if (!EzStorage.isRepresentable(amount))
                return TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount);
            final var storage = EzStorage.get(plugin);
            final var before = storage.getBalance(owner, currency.getName());
            final var refusal = EzStorage.refuseUnnoticeable(before, amount, currency);
            if (refusal.isPresent()) return refusal.get();
            final var changed = withdrawal
                    ? storage.withdrawAndGetBalance(owner, currency.getName(), amount.doubleValue())
                    : storage.depositAndGetBalance(owner, currency.getName(), amount.doubleValue());
            final var result = EzStorage.toResult(storage, changed, before, amount, currency, withdrawal);
            if (result.successful()) record(withdrawal ? amount.negate() : amount, currency);
            return result;
        });
    }

    /**
     * Adds a change to the history players see, like EzEconomy does for changes made through Vault.
     */
    private void record(final BigDecimal difference, final Currency currency) {
        LedgerRecorder.record(plugin, owner, currency.getName(), difference.doubleValue(), LedgerCategory.SHOP,
                plugin.resolveCallingPlugin());
    }
}
