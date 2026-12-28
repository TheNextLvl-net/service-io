package net.thenextlvl.service.providers.multibank;

import net.kyori.adventure.text.Component;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import pt.henrique.multibank.MultiBank;
import pt.henrique.multibank.util.MoneyUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.OptionalLong;

/**
 * The only currency of MultiBank, which counts money in cents.
 */
@NullMarked
record MultiBankCurrency(MultiBank plugin) implements Currency {
    static OptionalLong toCents(final BigDecimal amount) {
        try {
            return OptionalLong.of(amount.movePointRight(MoneyUtil.getDecimals()).longValueExact());
        } catch (final ArithmeticException ignored) {
            return OptionalLong.empty();
        }
    }

    static BigDecimal toAmount(final long cents) {
        return BigDecimal.valueOf(cents, MoneyUtil.getDecimals());
    }

    @Override
    public String getName() {
        return plugin.getConfig().getString("currency.name-singular", "Dollar");
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        final var cents = toCents(amount.setScale(MoneyUtil.getDecimals(), RoundingMode.HALF_EVEN));
        return Component.text(cents.isPresent()
                ? MoneyUtil.format(cents.getAsLong())
                : MoneyUtil.getSymbol() + amount.toPlainString());
    }

    @Override
    public Optional<Component> getSymbol() {
        return Optional.of(Component.text(MoneyUtil.getSymbol()));
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return Optional.of(Component.text(getName()));
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return Optional.of(Component.text(plugin.getConfig().getString("currency.name-plural", "Dollars")));
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return OptionalInt.of(MoneyUtil.getDecimals());
    }
}
