package net.thenextlvl.service.plugin.placeholder.economy;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import net.thenextlvl.service.plugin.placeholder.api.LastKnown;
import org.bukkit.OfflinePlayer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Objects;

/**
 * Balances for placeholders, which have to answer immediately.
 */
final class Balances {
    private final LastKnown<Key, BigDecimal> balances = new LastKnown<>(Duration.ofSeconds(1));

    /**
     * Returns the balance if it is in memory, otherwise the last known one while the current one is loaded.
     *
     * @param id       identifies the account within the placeholder store
     * @param account  the account
     * @param currency the currency
     * @return the balance, zero if it is not known yet
     */
    BigDecimal get(final Object id, final Account account, final Currency currency) {
        return account.getCachedBalance(currency)
                .or(() -> balances.get(new Key(account.getCurrencyProvider(), id, currency.getName()), account.getBalance(currency)))
                .orElse(BigDecimal.ZERO);
    }

    static String format(final Currency currency, final BigDecimal balance, final OfflinePlayer reader) {
        final Audience audience = Objects.requireNonNullElse(reader.getPlayer(), Audience.empty());
        return PlainTextComponentSerializer.plainText().serialize(currency.format(balance, audience));
    }

    private record Key(CurrencyProvider provider, Object id, String currency) {
    }
}
