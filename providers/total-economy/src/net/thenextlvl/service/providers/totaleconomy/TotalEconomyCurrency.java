package net.thenextlvl.service.providers.totaleconomy;

import com.ericgrandt.totaleconomy.model.TECurrency;
import net.kyori.adventure.text.Component;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A currency of TotalEconomy, identified by its code.
 */
@NullMarked
record TotalEconomyCurrency(com.ericgrandt.totaleconomy.api.model.Currency currency) implements Currency {
    /**
     * The database stores amounts as {@code DECIMAL(19, 4)}, whatever the currency is configured to have.
     */
    private static final int STORED_DIGITS = 4;
    static final BigDecimal MAX_BALANCE = new BigDecimal("999999999999999.9999");

    @Override
    public String getName() {
        return currency.code();
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return currency.format(amount);
    }

    @Override
    public Optional<Component> getSymbol() {
        return Optional.ofNullable(currency.symbol()).filter(symbol -> !symbol.isEmpty()).map(Component::text);
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return Optional.ofNullable(currency.name()).map(Component::text);
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return Optional.ofNullable(currency.pluralName()).map(Component::text);
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return OptionalInt.of(Math.clamp(currency.fractionalDigits(), 0, STORED_DIGITS));
    }

    @Override
    public Optional<BigDecimal> getStartBalance() {
        return currency instanceof final TECurrency implementation
                ? Optional.ofNullable(implementation.startingBalance())
                : Optional.empty();
    }

    @Override
    public Optional<BigDecimal> getMinBalance() {
        return Optional.of(BigDecimal.ZERO);
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return Optional.of(MAX_BALANCE);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(currency) ? Optional.of(type.cast(currency)) : Optional.empty();
    }
}
