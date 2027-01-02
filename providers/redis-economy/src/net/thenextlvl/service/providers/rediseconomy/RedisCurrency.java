package net.thenextlvl.service.providers.rediseconomy;

import dev.unnm3d.rediseconomy.api.RedisEconomyAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A currency of RedisEconomy, looked up by its name because a reload replaces the native objects.
 */
@NullMarked
record RedisCurrency(String name) implements Currency {
    static Optional<dev.unnm3d.rediseconomy.currency.Currency> find(final Currency currency) {
        return currency instanceof final RedisCurrency redis ? redis.find() : Optional.empty();
    }

    Optional<dev.unnm3d.rediseconomy.currency.Currency> find() {
        return Optional.ofNullable(RedisEconomyAPI.getAPI()).map(api -> api.getCurrencyByName(name));
    }

    @Override
    public String getName() {
        return name;
    }

    /**
     * {@inheritDoc}
     * <p>
     * Does the same as the plugin, which formats doubles with a shared format that is not safe to use from any thread.
     */
    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return find().map(currency -> {
            final var format = (DecimalFormat) currency.getDecimalFormat().clone();
            return parse(format.format(amount)
                    + (amount.compareTo(BigDecimal.ONE) == 0
                            ? currency.getCurrencySingular()
                            : currency.getCurrencyPlural()));
        }).orElseGet(() -> Component.text(amount.toPlainString()));
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return find().flatMap(currency -> name(currency.getCurrencySingular()));
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return find().flatMap(currency -> name(currency.getCurrencyPlural()));
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return find().map(currency -> OptionalInt.of(currency.fractionalDigits())).orElseGet(OptionalInt::empty);
    }

    @Override
    public Optional<BigDecimal> getStartBalance() {
        return find().map(currency -> BigDecimal.valueOf(currency.getStartingBalance()));
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return find().map(dev.unnm3d.rediseconomy.currency.Currency::getMaxBalance)
                .filter(Double::isFinite)
                .map(BigDecimal::valueOf);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return find().filter(type::isInstance).map(type::cast);
    }

    private static Optional<Component> name(final @Nullable String name) {
        return name == null || name.isBlank() ? Optional.empty() : Optional.of(parse(name.strip()));
    }

    private static Component parse(final String text) {
        return text.indexOf(LegacyComponentSerializer.SECTION_CHAR) >= 0
                ? LegacyComponentSerializer.legacySection().deserialize(text)
                : MiniMessage.miniMessage().deserialize(text);
    }
}
