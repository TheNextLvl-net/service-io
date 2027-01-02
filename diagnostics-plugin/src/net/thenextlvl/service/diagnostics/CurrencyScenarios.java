package net.thenextlvl.service.diagnostics;

import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.service.economy.currency.CurrencyProvider;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;

/**
 * The scenario of a {@link CurrencyProvider}, which economies and banks share.
 */
final class CurrencyScenarios {
    private CurrencyScenarios() {
    }

    static Scenario create(final String subject, final CurrencyProvider provider) {
        return Scenario.builder(subject, "currencies")
                .description("Reads the default currency, looks it up and formats an amount")
                .readOnly()
                .check("default currency", scope -> {
                    final var currency = provider.getDefaultCurrency();
                    Expect.that(!currency.getName().isBlank(), "the default currency has a blank name");
                    scope.note("default currency: " + currency.getName());
                })
                .check("currency lookup", scope -> {
                    final var currency = provider.getDefaultCurrency();
                    final var name = currency.getName();
                    final var found = Expect.present(provider.getCurrency(name), "getCurrency('" + name + "')");
                    Expect.equal(currency, found, "currency found by name");
                    Expect.equal(currency, provider.getDefaultCurrency(), "default currency read again");
                    Expect.that(provider.getCurrencies().contains(currency),
                            "getCurrencies() does not contain the default currency");
                    scope.note(provider.getCurrencies().size() + " currency/currencies");
                })
                .check("currency details", scope -> {
                    final var currency = provider.getDefaultCurrency();
                    scope.note("symbol: " + currency.getSymbol().map(Checks::plain).orElse("not provided"));
                    final var digits = currency.getFractionalDigits();
                    scope.note("fractional digits: "
                            + (digits.isPresent() ? String.valueOf(digits.getAsInt()) : "unlimited"));
                    scope.note("singular: "
                            + currency.getDisplayNameSingular(Locale.US).map(Checks::plain).orElse("not provided"));
                    scope.note("plural: "
                            + currency.getDisplayNamePlural(Locale.US).map(Checks::plain).orElse("not provided"));
                    scope.note("start, min and max balance: " + describe(currency.getStartBalance()) + ", "
                            + describe(currency.getMinBalance()) + ", " + describe(currency.getMaxBalance()));
                    scope.note(
                            "format(1234.56): " + Checks.plain(currency.format(new BigDecimal("1234.56"), Locale.US))
                    );
                })
                .build();
    }

    private static String describe(final Optional<BigDecimal> balance) {
        return balance.map(BigDecimal::toPlainString).orElse("not provided");
    }
}
