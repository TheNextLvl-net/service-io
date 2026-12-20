package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.Map;

final class EconomyConverter extends Converter<EconomyController> {
    public EconomyConverter(final Plugin plugin, final EconomyController source, final EconomyController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return source.loadAccounts().flatMap(accounts -> {
            Balances.checkWorlds(accounts, target, "accounts", report);
            if (report.isBlocked()) return Effect.succeed(null);
            final var currencies = Balances.mapCurrencies(source.getCurrencyController(),
                    target.getCurrencyController(), target, report);
            if (currencies == null) return Effect.succeed(null);
            return isolateAll(accounts, Balances::describe, account -> convert(account, currencies));
        });
    }

    private Effect<@Nullable Void> convert(final Account account, final Map<Currency, Currency> currencies) {
        return account.getWorld().map(world -> target.resolveAccount(account.getOwner(), world)
                        .flatMap(existing -> existing.map(Effect::succeed)
                                .orElseGet(() -> target.createAccount(account.getOwner(), world))))
                .orElseGet(() -> target.resolveAccount(account.getOwner())
                        .flatMap(existing -> existing.map(Effect::succeed)
                                .orElseGet(() -> target.createAccount(account.getOwner()))))
                .map(targetAccount -> {
                    Balances.copy(account, targetAccount, currencies, report);
                    return null;
                });
    }
}
