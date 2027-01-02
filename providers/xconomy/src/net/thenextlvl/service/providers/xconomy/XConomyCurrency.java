package net.thenextlvl.service.providers.xconomy;

import me.yic.xconomy.XConomyLoad;
import me.yic.xconomy.adapter.comp.CChat;
import me.yic.xconomy.data.DataFormat;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The only currency of XConomy. Its settings are read each time, because a reload replaces them.
 */
@NullMarked
record XConomyCurrency() implements Currency {
    /**
     * The columns in MySQL and MariaDB are {@code double(20,2)}, whatever the currency is configured to have.
     */
    private static final int MYSQL_DIGITS = 2;

    @Override
    public String getName() {
        return "money";
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return MiniMessage.miniMessage().deserialize(display(amount));
    }

    /**
     * Formats one amount at a time, because XConomy shares a number format that is not safe to use from any thread.
     */
    private static synchronized String display(final BigDecimal amount) {
        return DataFormat.shown(amount);
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return parse(XConomyLoad.Config.SINGULAR_NAME);
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return parse(XConomyLoad.Config.PLURAL_NAME);
    }

    @Override
    public OptionalInt getFractionalDigits() {
        if (DataFormat.isint) return OptionalInt.of(0);
        return OptionalInt.of(XConomyLoad.DConfig.isMySQL()
                ? Math.min(DataFormat.decimalPlaces, MYSQL_DIGITS)
                : DataFormat.decimalPlaces);
    }

    @Override
    public Optional<BigDecimal> getStartBalance() {
        return Optional.of(BigDecimal.valueOf(XConomyLoad.Config.INITIAL_BAL));
    }

    @Override
    public Optional<BigDecimal> getMinBalance() {
        return Optional.of(BigDecimal.ZERO);
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return Optional.of(DataFormat.maxNumber);
    }

    private static Optional<Component> parse(final @Nullable String name) {
        return Optional.ofNullable(name)
                .filter(text -> !text.isBlank())
                .map(text -> CChat.translateAlternateColorCodes('&', text))
                .map(MiniMessage.miniMessage()::deserialize);
    }
}
