package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.service.capability.CapabilityProvider;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyCapability;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyController;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

final class Balances {
    private Balances() {
    }

    /**
     * Records a blocker for every account scoped to a world when the target cannot hold world-scoped accounts.
     *
     * @param accounts the source accounts
     * @param target   the target
     * @param kind     a description of the accounts, like "accounts" or "banks"
     * @param report   the report to record problems in
     */
    static void checkWorlds(
            final Collection<? extends Account> accounts,
            final CapabilityProvider<EconomyCapability> target,
            final String kind, final ConversionReport report
    ) {
        if (target.hasCapability(EconomyCapability.MULTI_WORLD)) return;
        final var scoped = accounts.stream().filter(account -> account.getWorld().isPresent()).count();
        if (scoped > 0)
            report.block(scoped + " " + kind + " are scoped to a world, but the target does not support multiple worlds");
    }

    /**
     * Maps every source currency to the target currency that should receive its balances.
     * <p>
     * A currency is matched by name first. Missing currencies are created when the target supports it.
     * Otherwise, the source default currency falls back to the target default currency, which is reported as a warning.
     * Currencies without any counterpart are recorded as blockers, and nothing is created in that case.
     *
     * @return the mapping, or {@code null} if the report contains blockers
     */
    static @Nullable Map<Currency, Currency> mapCurrencies(
            final CurrencyController source,
            final CurrencyController target,
            final CapabilityProvider<EconomyCapability> targetProvider,
            final ConversionReport report
    ) {
        final var sourceDefault = source.getDefaultCurrency();
        final var canCreate = targetProvider.hasCapability(EconomyCapability.CURRENCY_CREATION);
        final var existing = new LinkedHashMap<Currency, Currency>();
        final var missing = new LinkedHashMap<Currency, Boolean>();

        source.getCurrencies().forEach(currency -> target.getCurrency(currency.getName()).ifPresentOrElse(
                match -> existing.put(currency, match),
                () -> {
                    if (canCreate) missing.put(currency, true);
                    else if (currency.getName().equals(sourceDefault.getName())) {
                        final var targetDefault = target.getDefaultCurrency();
                        report.warn("Currency '" + currency.getName() + "' does not exist in the target, its balances are copied into the target default currency '" + targetDefault.getName() + "'");
                        existing.put(currency, targetDefault);
                    } else
                        report.block("Currency '" + currency.getName() + "' does not exist in the target, and the target cannot create currencies");
                }));

        if (report.isBlocked()) return null;
        final var mapping = new LinkedHashMap<>(existing);
        missing.keySet().forEach(currency -> mapping.put(currency, target.createCurrency(currency.toData())));
        return mapping;
    }

    /**
     * Copies every balance the source account holds into the target account,
     * recording each rejected balance as a failure.
     */
    static void copy(final Account source, final Account target, final Map<Currency, Currency> currencies, final ConversionReport report) {
        currencies.forEach((sourceCurrency, targetCurrency) -> {
            if (!source.canHold(sourceCurrency)) return;
            final var balance = source.getBalance(sourceCurrency);
            final var result = target.setBalance(balance, targetCurrency);
            if (result.successful()) return;
            report.fail("balance of " + describe(source) + " (" + balance + " " + targetCurrency.getName() + ")",
                    new IllegalStateException("target rejected the balance: " + result.status()));
        });
    }

    static String describe(final Account account) {
        final var world = account.getWorld().map(w -> " in world " + w.getName()).orElse("");
        if (account instanceof final Bank bank)
            return "bank '" + bank.getName() + "'" + world;
        return "account " + account.getOwner() + world;
    }
}
