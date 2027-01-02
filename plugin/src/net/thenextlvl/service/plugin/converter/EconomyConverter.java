package net.thenextlvl.service.plugin.converter;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.Map;

final class EconomyConverter extends Converter<EconomyController> {
    public EconomyConverter(final Plugin plugin, final EconomyController source, final EconomyController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return source.getAccounts().flatMap(accounts -> {
            final var currencies = Balances.mapCurrencies(source, target, report);
            if (currencies == null) return Effect.succeed(null);
            return isolateAll(accounts, Balances::describe, account -> convert(account, currencies));
        });
    }

    private Effect<@Nullable Void> convert(final PlayerAccount account, final Map<Currency, Currency> currencies) {
        final var owner = account.getOwner();
        final var converted = target.getAccount(owner);
        return converted.exists()
                .flatMap(exists -> exists
                        ? Effect.succeed(false)
                        : target.getFeature(AccountCreation.class)
                                .map(creation -> creation.createAccount(owner))
                                .orElseGet(() -> Effect.succeed(false)))
                .andThen(Balances.copy(account, converted, currencies, report));
    }
}
