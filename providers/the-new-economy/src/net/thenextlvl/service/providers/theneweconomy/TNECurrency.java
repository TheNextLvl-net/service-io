package net.thenextlvl.service.providers.theneweconomy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.economy.currency.Currency;
import net.tnemc.core.EconomyManager;
import net.tnemc.core.TNECore;
import net.tnemc.core.account.holdings.HoldingsEntry;
import net.tnemc.core.currency.format.CurrencyFormatter;
import net.tnemc.core.manager.CurrencyManager;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A currency of TheNewEconomy, looked up by its identifier because a reload replaces the native objects.
 */
@NullMarked
record TNECurrency(String identifier) implements Currency {
    TNECurrency(final net.tnemc.core.currency.Currency currency) {
        this(currency.getIdentifier());
    }

    static Optional<net.tnemc.core.currency.Currency> find(final Currency currency) {
        return currency instanceof final TNECurrency tne ? tne.find() : Optional.empty();
    }

    Optional<net.tnemc.core.currency.Currency> find() {
        final var currencies = TNECore.eco().currency();
        return Optional.ofNullable(currencies.getCurIDMap().get(identifier)).flatMap(currencies::find);
    }

    @Override
    public String getName() {
        return identifier;
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return find().map(currency -> new HoldingsEntry(
                        TNECore.eco().region().defaultRegion(), currency.getUid(), amount, EconomyManager.NORMAL
                ))
                .flatMap(entry -> parse(CurrencyFormatter.format(null, entry)))
                .orElseGet(() -> Component.text(amount.toPlainString()));
    }

    @Override
    public Optional<Component> getSymbol() {
        return find().flatMap(currency -> parse(currency.getSymbol()));
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return find().flatMap(currency -> parse(currency.getDisplay()));
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return find().flatMap(currency -> parse(currency.getDisplayPlural()));
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return find().map(net.tnemc.core.currency.Currency::getDecimalPlaces)
                .filter(digits -> digits >= 0)
                .map(OptionalInt::of)
                .orElseGet(OptionalInt::empty);
    }

    @Override
    public Optional<BigDecimal> getStartBalance() {
        return find().map(net.tnemc.core.currency.Currency::getStartingHoldings);
    }

    @Override
    public Optional<BigDecimal> getMinBalance() {
        return find().map(TNECurrency::minimum);
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return find().map(net.tnemc.core.currency.Currency::getMaxBalance)
                .filter(maximum -> maximum.compareTo(CurrencyManager.largestSupported) < 0);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return find().filter(type::isInstance).map(type::cast);
    }

    static BigDecimal minimum(final net.tnemc.core.currency.Currency currency) {
        return currency.negativeSupport() ? currency.getMinBalance() : currency.getMinBalance().max(BigDecimal.ZERO);
    }

    private static Optional<Component> parse(final @Nullable String text) {
        if (text == null || text.isEmpty()) return Optional.empty();
        return Optional.of(text.indexOf(LegacyComponentSerializer.SECTION_CHAR) >= 0
                ? LegacyComponentSerializer.legacySection().deserialize(text)
                : MiniMessage.miniMessage().deserialize(text));
    }
}
