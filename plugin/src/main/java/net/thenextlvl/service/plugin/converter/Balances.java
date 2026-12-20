package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.service.capability.CapabilityProvider;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyCapability;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyController;

import java.util.LinkedHashMap;
import java.util.Map;

final class Balances {
    private Balances() {
    }

    /**
     * Maps every source currency to the target currency that should receive its balances.
     * <p>
     * A currency is matched by name first. Missing currencies are created when the target supports it.
     * Otherwise, the source default currency falls back to the target default currency.
     *
     * @throws IllegalStateException if a source currency has no counterpart in the target
     */
    static Map<Currency, Currency> mapCurrencies(
            final CurrencyController source,
            final CurrencyController target,
            final CapabilityProvider<EconomyCapability> targetProvider
    ) throws IllegalStateException {
        final var sourceDefault = source.getDefaultCurrency();
        final var mapping = new LinkedHashMap<Currency, Currency>();
        source.getCurrencies().forEach(currency -> mapping.put(currency, target.getCurrency(currency.getName())
                .orElseGet(() -> {
                    if (targetProvider.hasCapability(EconomyCapability.CURRENCY_CREATION))
                        return target.createCurrency(currency.toData());
                    if (currency.getName().equals(sourceDefault.getName()))
                        return target.getDefaultCurrency();
                    throw new IllegalStateException("Target has no currency named '" + currency.getName()
                            + "' and does not support creating currencies");
                })));
        return mapping;
    }

    /**
     * Copies every balance the source account holds into the target account.
     *
     * @throws IllegalStateException if the target rejects a balance
     */
    static void copy(final Account source, final Account target, final Map<Currency, Currency> currencies) throws IllegalStateException {
        currencies.forEach((sourceCurrency, targetCurrency) -> {
            if (!source.canHold(sourceCurrency)) return;
            final var balance = source.getBalance(sourceCurrency);
            final var result = target.setBalance(balance, targetCurrency);
            if (result.successful()) return;
            throw new IllegalStateException("Failed to set balance of " + describe(source) + " to "
                    + balance + " " + targetCurrency.getName() + ": " + result.status());
        });
    }

    private static String describe(final Account account) {
        final var world = account.getWorld().map(w -> " in world " + w.getName()).orElse("");
        if (account instanceof final Bank bank)
            return "bank '" + bank.getName() + "'" + world;
        return "account " + account.getOwner() + world;
    }
}
