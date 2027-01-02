package net.thenextlvl.service.plugin.converter;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

final class Balances {
    private Balances() {
    }

    /**
     * Maps every source currency to the target currency that should receive its balances.
     * <p>
     * A currency is matched by name first. Otherwise, the source default currency falls back to the target default
     * currency, which is reported as a warning. Currencies without a counterpart are recorded as blockers, and so are
     * several currencies that would end up in the same target currency and overwrite each other.
     *
     * @return the mapping, or {@code null} if the report contains blockers
     */
    static @Nullable Map<Currency, Currency> mapCurrencies(
            final CurrencyProvider source, final CurrencyProvider target, final ConversionReport report
    ) {
        final var sourceDefault = source.getDefaultCurrency();
        final var targetDefault = target.getDefaultCurrency();
        final var mapping = new LinkedHashMap<Currency, Currency>();

        source.getCurrencies().forEach(currency -> target.getCurrency(currency.getName()).ifPresentOrElse(
                match -> mapping.put(currency, match),
                () -> {
                    if (currency.getName().equals(sourceDefault.getName())) {
                        report.warn("Currency '" + currency.getName()
                                + "' does not exist in the target, its balances are copied into the target default currency '"
                                + targetDefault.getName() + "'");
                        mapping.put(currency, targetDefault);
                    } else
                        report.block("Currency '" + currency.getName()
                                + "' does not exist in the target, create it there first");
                }
        ));

        mapping.keySet().stream()
                .collect(Collectors.groupingBy(currency -> mapping.get(currency).getName(),
                        Collectors.mapping(Currency::getName, Collectors.joining("', '"))))
                .forEach((name, sources) -> {
                    if (sources.contains("', '")) report.block("The currencies '" + sources
                            + "' would all be copied into the target currency '" + name + "' and overwrite each other");
                });
        return report.isBlocked() ? null : mapping;
    }

    /**
     * Copies every balance the source account holds into the target account, one after another,
     * recording each rejected balance as a failure.
     *
     * @return a lazy effect that completes once every balance is copied or rejected
     */
    static Effect<@Nullable Void> copy(
            final Account source, final Account target,
            final Map<Currency, Currency> currencies, final ConversionReport report
    ) {
        Effect<@Nullable Void> copied = Effect.succeed(null);
        for (final var entry : currencies.entrySet()) {
            if (!source.canHold(entry.getKey())) continue;
            copied = copied.andThen(copy(source, target, entry.getKey(), entry.getValue(), report));
        }
        return copied;
    }

    private static Effect<@Nullable Void> copy(
            final Account source, final Account target,
            final Currency sourceCurrency, final Currency targetCurrency, final ConversionReport report
    ) {
        return source.getBalance(sourceCurrency).flatMap(balance -> {
            final var rounded = targetCurrency.round(balance);
            return target.setBalance(rounded, targetCurrency).map(result -> {
                final var amount = balance.toPlainString() + " " + targetCurrency.getName();
                if (!result.successful()) report.fail("balance of " + describe(source) + " (" + amount + ")",
                        new IllegalStateException("target rejected the balance: " + result.status()
                                + result.message().map(message -> " (" + message + ")").orElse("")));
                else if (rounded.compareTo(balance) != 0)
                    report.warn("The balance of " + describe(source) + " (" + amount
                            + ") was rounded to " + rounded.toPlainString());
                return null;
            });
        });
    }

    static String describe(final Account account) {
        return switch (account) {
            case final Bank bank -> "bank '" + bank.getName() + "'";
            case final PlayerAccount player -> "account " + player.getOwner();
            default -> "account " + account;
        };
    }
}
