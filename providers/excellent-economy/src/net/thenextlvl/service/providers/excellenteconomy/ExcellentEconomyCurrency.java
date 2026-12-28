package net.thenextlvl.service.providers.excellenteconomy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import su.nightexpress.excellenteconomy.api.ExcellentEconomyAPI;
import su.nightexpress.excellenteconomy.api.currency.ExcellentCurrency;
import su.nightexpress.nightcore.util.text.night.NightMessage;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Holds the id instead of the native currency, which is replaced when the plugin reloads.
 */
@NullMarked
record ExcellentEconomyCurrency(ExcellentEconomyController controller, String id) implements Currency {
    @Override
    public String getName() {
        return id;
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return find().map(currency -> component(currency.format(amount.doubleValue())))
                .orElseGet(() -> Component.text(amount.toPlainString() + " " + id));
    }

    @Override
    public Optional<Component> getSymbol() {
        return find().map(ExcellentCurrency::getSymbol).filter(symbol -> !symbol.isEmpty())
                .map(ExcellentEconomyCurrency::component);
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return find().map(ExcellentCurrency::getName).map(ExcellentEconomyCurrency::component);
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return getDisplayNameSingular(locale);
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return find().filter(ExcellentCurrency::isInteger).isPresent() ? OptionalInt.of(0) : OptionalInt.empty();
    }

    @Override
    public Optional<BigDecimal> getStartBalance() {
        return find().map(ExcellentCurrency::getStartValue).map(BigDecimal::valueOf);
    }

    @Override
    public Optional<BigDecimal> getMinBalance() {
        return Optional.of(BigDecimal.ZERO);
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return find().filter(ExcellentCurrency::isLimited).map(ExcellentCurrency::getMaxValue).map(BigDecimal::valueOf);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return find().filter(type::isInstance).map(type::cast);
    }

    ExcellentCurrency require() {
        return find().orElseThrow(() -> new IllegalStateException("The currency " + id + " does not exist anymore"));
    }

    private Optional<ExcellentCurrency> find() {
        return controller.findApi().flatMap((final ExcellentEconomyAPI api) -> api.currencyById(id));
    }

    private static Component component(final String text) {
        return LegacyComponentSerializer.legacySection().deserialize(NightMessage.asLegacy(text));
    }
}
