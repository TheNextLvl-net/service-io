package net.thenextlvl.service.providers.theneweconomy;

import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import net.tnemc.core.TNECore;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The currencies players and banks share. {@code TNEAPI#getDefaultCurrency()} calls itself forever, so they are read
 * from the currency manager.
 */
@NullMarked
interface TNECurrencyProvider extends CurrencyProvider {
    @Override
    default Currency getDefaultCurrency() {
        return new TNECurrency(TNECore.eco().currency().defaultCurrency());
    }

    @Override
    default Set<Currency> getCurrencies() {
        return TNECore.eco().currency().currencies().stream()
                .map(TNECurrency::new)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    default Optional<Currency> getCurrency(final String name) {
        final var currency = new TNECurrency(name);
        return currency.find().map(ignored -> currency);
    }
}
