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
            Balances.checkWorlds(banks, target, "banks", report);
            if (report.isBlocked()) return CompletableFuture.completedFuture(null);
            final var currencies = Balances.mapCurrencies(source.getCurrencyController(),
                    target.getCurrencyController(), target, report);
            if (currencies == null) return CompletableFuture.completedFuture(null);
            return CompletableFuture.allOf(banks.stream()
                    .map(bank -> isolate(Balances.describe(bank), () -> convert(bank, currencies)))
                    .toArray(CompletableFuture[]::new));
        });
    }

    private CompletableFuture<Void> convert(final Bank bank, final Map<Currency, Currency> currencies) {
        return bank.getWorld().map(world -> target.createBank(bank.getOwner(), bank.getName(), world))
                .orElseGet(() -> target.createBank(bank.getOwner(), bank.getName()))
                .thenAccept(targetBank -> {
                    Balances.copy(bank, targetBank, currencies, report);
                    bank.getMembers().forEach(member -> report.expect(targetBank.addMember(member),
                            "Member " + member + " of " + Balances.describe(bank) + " was not added"));
                });
    }
}
