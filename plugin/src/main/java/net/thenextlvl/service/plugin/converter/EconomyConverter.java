package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

final class EconomyConverter extends Converter<EconomyController> {
    public EconomyConverter(final Plugin plugin, final EconomyController source, final EconomyController target) {
        super(plugin, source, target);
    }

    @Override
    public CompletableFuture<Void> convert() {
        return source.loadAccounts().thenCompose(accounts -> {
            final var currencies = Balances.mapCurrencies(source.getCurrencyController(),
                    target.getCurrencyController(), target);
            return CompletableFuture.allOf(accounts.stream()
                    .map(account -> convert(account, currencies))
                    .toArray(CompletableFuture[]::new));
        });
    }

    private CompletableFuture<Void> convert(final Account account, final Map<Currency, Currency> currencies) {
        return account.getWorld().map(world -> target.resolveAccount(account.getOwner(), world)
                        .thenCompose(existing -> existing.map(CompletableFuture::completedFuture)
                                .orElseGet(() -> target.createAccount(account.getOwner(), world))))
                .orElseGet(() -> target.resolveAccount(account.getOwner())
                        .thenCompose(existing -> existing.map(CompletableFuture::completedFuture)
                                .orElseGet(() -> target.createAccount(account.getOwner()))))
                .thenAccept(targetAccount -> Balances.copy(account, targetAccount, currencies));
    }
}
