package net.thenextlvl.service.plugin.wrapper.service.model;

import net.kyori.adventure.text.Component;
import net.milkbowl.vault2.economy.Economy;
import net.thenextlvl.service.economy.currency.Currency;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A currency of a VaultUnlocked economy. VaultUnlocked only knows the display names of the default currency.
 */
public record VaultUnlockedCurrency(Economy economy, String currency, String pluginName) implements Currency {
    @Override
    public String getName() {
        return currency;
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        if (!isDefault()) return Optional.empty();
        return Optional.of(economy.defaultCurrencyNameSingular(pluginName))
                .filter(name -> !name.isEmpty())
                .map(Component::text);
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        if (!isDefault()) return Optional.empty();
        return Optional.of(economy.defaultCurrencyNamePlural(pluginName))
                .filter(name -> !name.isEmpty())
                .map(Component::text);
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return Component.text(economy.format(pluginName, amount, currency));
    }

    @Override
    public OptionalInt getFractionalDigits() {
        final var digits = economy.fractionalDigits(pluginName);
        return digits < 0 ? OptionalInt.empty() : OptionalInt.of(digits);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(economy) ? Optional.of(type.cast(economy)) : Optional.empty();
    }

    boolean isDefault() {
        return currency.equals(economy.getDefaultCurrency(pluginName));
    }
}
