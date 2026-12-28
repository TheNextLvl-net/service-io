package net.thenextlvl.service.plugin.wrapper.service.model;

import net.kyori.adventure.text.Component;
import net.milkbowl.vault.economy.Economy;
import net.thenextlvl.service.economy.currency.Currency;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

public record WrappedCurrency(Economy economy) implements Currency {
    private static final BigDecimal NOISE = new BigDecimal("0.000001");

    @Override
    public String getName() {
        return economy.getName();
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return Optional.ofNullable(economy.currencyNameSingular()).filter(name -> !name.isEmpty()).map(Component::text);
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return Optional.ofNullable(economy.currencyNamePlural()).filter(name -> !name.isEmpty()).map(Component::text);
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return Component.text(economy.format(amount.doubleValue()));
    }

    @Override
    public OptionalInt getFractionalDigits() {
        final var digits = economy.fractionalDigits();
        return digits < 0 ? OptionalInt.empty() : OptionalInt.of(digits);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(economy) ? Optional.of(type.cast(economy)) : Optional.empty();
    }

    /**
     * Converts a balance of the economy, without the noise of binary fractions: {@code 0.30000000000000004} becomes
     * {@code 0.3}. A balance that really has more digits than the currency is not changed, so it is never overstated.
     *
     * @param balance the balance the economy returned
     * @return the exact balance
     */
    BigDecimal toBalance(final double balance) {
        final var exact = BigDecimal.valueOf(balance);
        final var rounded = round(exact);
        return rounded.subtract(exact).abs().compareTo(NOISE) < 0 ? rounded : exact;
    }
}
