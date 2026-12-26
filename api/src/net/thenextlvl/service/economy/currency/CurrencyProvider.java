package net.thenextlvl.service.economy.currency;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Optional;
import java.util.Set;

/**
 * Provides the currencies of an economy or a bank.
 * <p>
 * A provider with a single currency only implements {@link #getDefaultCurrency()}.
 *
 * @implSpec All methods answer from memory and may be called from any thread.
 * @since 3.0.0
 */
public interface CurrencyProvider {
    /**
     * Returns the currency that is used when none is specified.
     * <p>
     * Plugins can change their default currency when they reload, so do not keep the returned currency.
     *
     * @return the default currency
     * @since 3.0.0
     */
    @Contract(pure = true)
    Currency getDefaultCurrency();

    /**
     * Returns every currency, including the default currency.
     *
     * @return all currencies
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    default Set<Currency> getCurrencies() {
        return Set.of(getDefaultCurrency());
    }

    /**
     * Returns the currency with the given name.
     *
     * @param name the {@link Currency#getName() name} of the currency
     * @return the currency, or empty if there is no currency with that name
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<Currency> getCurrency(final String name) {
        return getCurrencies().stream().filter(currency -> currency.getName().equals(name)).findAny();
    }
}
