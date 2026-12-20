package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

public final class BankConverter extends Converter<BankController> {
    public BankConverter(final Plugin plugin, final BankController source, final BankController target) {
        super(plugin, source, target);
    }

    @Override
    public CompletableFuture<Void> convert() {
        return source.loadBanks().thenCompose(banks -> {
            final var currencies = Balances.mapCurrencies(source.getCurrencyController(),
                    target.getCurrencyController(), target);
            return CompletableFuture.allOf(banks.stream()
                    .map(bank -> convert(bank, currencies))
                    .toArray(CompletableFuture[]::new));
        });
    }

    private CompletableFuture<Void> convert(final Bank bank, final Map<Currency, Currency> currencies) {
        return bank.getWorld().map(world -> target.createBank(bank.getOwner(), bank.getName(), world))
                .orElseGet(() -> target.createBank(bank.getOwner(), bank.getName()))
                .thenAccept(targetBank -> {
                    Balances.copy(bank, targetBank, currencies);
                    bank.getMembers().forEach(targetBank::addMember);
                });
    }
}
