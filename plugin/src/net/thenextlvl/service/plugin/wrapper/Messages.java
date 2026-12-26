package net.thenextlvl.service.plugin.wrapper;

import net.thenextlvl.service.economy.TransactionResult;
import org.jspecify.annotations.Nullable;

/**
 * Error messages of transactions for Vault callers.
 */
public final class Messages {
    private Messages() {
    }

    /**
     * Returns the provider's explanation, or a description of the status if there is none.
     *
     * @param result the result of the transaction
     * @return the message, or {@code null} if the transaction succeeded
     */
    public static @Nullable String of(final TransactionResult result) {
        if (result.successful()) return null;
        return result.message().orElseGet(() -> switch (result.status()) {
            case SUCCESS -> "";
            case INSUFFICIENT_FUNDS -> "Insufficient funds";
            case LIMIT_REACHED -> "Balance limit reached";
            case INVALID_AMOUNT -> "Invalid amount";
            case CURRENCY_NOT_SUPPORTED -> "Currency not supported";
            case ACCOUNT_NOT_FOUND -> "Account not found";
            case DENIED -> "Transaction denied";
            case FAILURE -> "Transaction failed";
        });
    }
}
