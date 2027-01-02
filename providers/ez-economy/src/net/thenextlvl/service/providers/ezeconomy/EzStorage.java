package net.thenextlvl.service.providers.ezeconomy;

import com.skyblockexp.ezeconomy.api.storage.EconomyMutationResult;
import com.skyblockexp.ezeconomy.api.storage.StorageProvider;
import com.skyblockexp.ezeconomy.core.EzEconomyPlugin;
import com.skyblockexp.ezeconomy.storage.YMLStorageProvider;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * What accounts of players and banks have in common when they use the storage of EzEconomy, which counts in doubles,
 * blocks and reports most of its problems only to the log.
 */
@NullMarked
final class EzStorage {
    private static final String STORAGE_FAILURE = "Storage failure";

    private EzStorage() {
    }

    /**
     * Returns the storage after writing the changes that were made through Vault and are still waiting. This blocks.
     */
    static StorageProvider get(final EzEconomyPlugin plugin) {
        final var storage = plugin.getStorageOrWarn();
        if (storage == null) throw new IllegalStateException("The storage of EzEconomy is not available");
        return storage;
    }

    static boolean isRepresentable(final BigDecimal amount) {
        final var value = amount.doubleValue();
        return Double.isFinite(value) && BigDecimal.valueOf(value).compareTo(amount) == 0;
    }

    /**
     * Refuses a change that is too small to make a difference to a very high balance, or that would exceed what a
     * double can hold.
     */
    static Optional<TransactionResult> refuseUnnoticeable(
            final double balance, final BigDecimal amount, final Currency currency
    ) {
        final var value = amount.doubleValue();
        return balance + value == balance || balance - value == balance || !Double.isFinite(balance + value)
                ? Optional.of(TransactionResult.refused(Status.LIMIT_REACHED, currency, amount))
                : Optional.empty();
    }

    static TransactionResult toResult(
            final StorageProvider storage, final EconomyMutationResult result, final double before,
            final BigDecimal amount, final Currency currency, final boolean withdrawal
    ) {
        if (result.isSuccess()) {
            if (storage instanceof YMLStorageProvider && result.getBalance() == before)
                throw new IllegalStateException("EzEconomy could not write its files");
            return TransactionResult.success(currency, amount, BigDecimal.valueOf(result.getBalance()));
        }
        if (withdrawal
                && result.getBalance() < amount.doubleValue()
                && !STORAGE_FAILURE.equals(result.getFailureReason()))
            return TransactionResult.refused(Status.INSUFFICIENT_FUNDS, currency, amount);
        throw new IllegalStateException("EzEconomy could not complete a transaction: " + result.getFailureReason());
    }

    static TransactionResult verifyBalance(final double stored, final BigDecimal balance, final Currency currency) {
        if (currency.round(BigDecimal.valueOf(stored)).compareTo(balance) != 0)
            throw new IllegalStateException("The balance should be " + balance.toPlainString() + " but is " + stored);
        return TransactionResult.success(currency, balance, balance);
    }
}
