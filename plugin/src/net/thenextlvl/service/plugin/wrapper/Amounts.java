package net.thenextlvl.service.plugin.wrapper;

import net.thenextlvl.service.economy.currency.Currency;

import java.math.BigDecimal;

/**
 * Amounts of Vault callers, which do not have to respect the digits of a currency.
 */
public final class Amounts {
    private Amounts() {
    }

    /**
     * Rounds an amount to what the currency can hold. An amount that would become zero is returned as it is, so that
     * the account refuses it instead of giving something away for free.
     *
     * @param amount   the amount of the caller
     * @param currency the currency
     * @return the amount to use in the transaction
     */
    public static BigDecimal round(final BigDecimal amount, final Currency currency) {
        final var rounded = currency.round(amount);
        return rounded.signum() == 0 ? amount : rounded;
    }
}
