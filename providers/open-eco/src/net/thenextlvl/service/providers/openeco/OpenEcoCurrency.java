package net.thenextlvl.service.providers.openeco;

import dev.alexisbinh.openeco.api.CurrencyInfo;
import dev.alexisbinh.openeco.api.OpenEcoApi;
import net.kyori.adventure.text.Component;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Holds the id instead of the native currency, which is replaced when the plugin reloads.
 */
@NullMarked
record OpenEcoCurrency(OpenEcoEconomyController controller, String id) implements Currency {
    @Override
    public String getName() {
        return id;
    }

    /**
     * OpenEco throws for amounts it cannot store, those are formatted without its help. Rounding can add a digit, so
     * the rounded amount is checked too.
     */
    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return Component.text(controller.findApi().filter(api -> isPersistable(api, amount))
                .flatMap(api -> find()
                        .map(info -> amount.setScale(info.fractionalDigits(), RoundingMode.HALF_UP))
                        .filter(rounded -> isPersistable(api, rounded))
                        .map(rounded -> api.format(rounded, id)))
                .orElseGet(() -> amount.toPlainString() + " " + id));
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return find().map(CurrencyInfo::singularName).map(Component::text);
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return find().map(CurrencyInfo::pluralName).map(Component::text);
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return find().map(info -> OptionalInt.of(info.fractionalDigits())).orElseGet(OptionalInt::empty);
    }

    @Override
    public Optional<BigDecimal> getStartBalance() {
        return find().map(CurrencyInfo::startingBalance);
    }

    @Override
    public Optional<BigDecimal> getMinBalance() {
        return Optional.of(BigDecimal.ZERO);
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return find().map(CurrencyInfo::maxBalance);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return find().filter(type::isInstance).map(type::cast);
    }

    /**
     * Asks OpenEco whether it can store an amount.
     * Versions before 1.8.0 cannot tell, for them the digits are counted.
     */
    static boolean isPersistable(final OpenEcoApi api, final BigDecimal amount) {
        try {
            return api.isPersistableAmount(amount);
        } catch (final NoSuchMethodError ignored) {
            return isStorable(amount);
        }
    }

    /**
     * Balances are stored with 22 digits before and 8 digits after the decimal point.
     * <p>
     * This method is only used as a fallback for OpenEco versions before 1.8.0
     */
    private static boolean isStorable(final BigDecimal amount) {
        return (long) amount.precision() - amount.scale() <= 22 && amount.stripTrailingZeros().scale() <= 8;
    }

    private Optional<CurrencyInfo> find() {
        return controller.findApi().map(api -> api.getCurrencyInfo(id));
    }
}
