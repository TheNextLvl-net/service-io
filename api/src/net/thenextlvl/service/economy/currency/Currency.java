package net.thenextlvl.service.economy.currency;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;
import net.thenextlvl.service.NativeAccess;
import org.jetbrains.annotations.Contract;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * A currency of an economy.
 * <p>
 * Providers have to implement {@link #getName()} and {@link #format(BigDecimal, Locale)}. Everything else is optional,
 * because many economies do not know it.
 *
 * @implSpec All methods answer from memory and may be called from any thread. Two currencies of the same provider with
 * the same name must be equal, which makes a record a good implementation.
 * @since 3.0.0
 */
public interface Currency extends NativeAccess {
    /**
     * Returns the name that identifies the currency within its provider.
     *
     * @return the unique name of the currency
     * @since 3.0.0
     */
    @Contract(pure = true)
    String getName();

    /**
     * Formats an amount of this currency for display.
     *
     * @param amount the amount to format
     * @param locale the locale to format the amount in, which providers may ignore
     * @return the formatted amount
     * @since 3.0.0
     */
    @Contract(pure = true)
    Component format(BigDecimal amount, Locale locale);

    /**
     * Formats an amount of this currency in the language of its reader.
     *
     * @param amount   the amount to format
     * @param audience the reader, {@link Locale#US} is used if their language is unknown
     * @return the formatted amount
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Component format(final BigDecimal amount, final Audience audience) {
        return format(amount, audience.getOrDefault(Identity.LOCALE, Locale.US));
    }

    /**
     * Returns the symbol of the currency, such as {@code $}.
     *
     * @return the symbol, or empty if the currency has none
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<Component> getSymbol() {
        return Optional.empty();
    }

    /**
     * Returns what one unit of the currency is called, such as {@code Dollar}.
     *
     * @param locale the language of the name, which providers may ignore
     * @return the singular display name, or empty if the currency has none
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<Component> getDisplayNameSingular(final Locale locale) {
        return Optional.empty();
    }

    /**
     * Returns what several units of the currency are called, such as {@code Dollars}.
     *
     * @param locale the language of the name, which providers may ignore
     * @return the plural display name, or empty if the currency has none
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<Component> getDisplayNamePlural(final Locale locale) {
        return Optional.empty();
    }

    /**
     * Returns how many digits an amount can have after the decimal point.
     *
     * @return the number of digits, or empty if the number is unlimited or unknown
     * @since 3.0.0
     */
    @Contract(pure = true)
    default OptionalInt getFractionalDigits() {
        return OptionalInt.empty();
    }

    /**
     * Returns the balance new accounts start with.
     *
     * @return the start balance, or empty if it is unknown
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<BigDecimal> getStartBalance() {
        return Optional.empty();
    }

    /**
     * Returns the lowest balance an account can have.
     *
     * @return the minimum balance, or empty if there is no limit or it is unknown
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<BigDecimal> getMinBalance() {
        return Optional.empty();
    }

    /**
     * Returns the highest balance an account can have.
     *
     * @return the maximum balance, or empty if there is no limit or it is unknown
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<BigDecimal> getMaxBalance() {
        return Optional.empty();
    }

    /**
     * Rounds an amount to the {@link #getFractionalDigits() digits} this currency can hold.
     * <p>
     * Transactions refuse amounts with more digits, so round the results of calculations such as taxes first.
     *
     * @param amount the amount to round
     * @return the rounded amount
     * @since 3.0.0
     */
    @Contract(pure = true)
    default BigDecimal round(final BigDecimal amount) {
        final var digits = getFractionalDigits();
        if (digits.isEmpty() || amount.stripTrailingZeros().scale() <= digits.getAsInt()) return amount;
        return amount.setScale(digits.getAsInt(), RoundingMode.HALF_EVEN);
    }
}
