package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.Map;

public final class BankConverter extends Converter<BankController> {
    public BankConverter(final Plugin plugin, final BankController source, final BankController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return source.loadBanks().flatMap(banks -> {
            Balances.checkWorlds(banks, target, "banks", report);
            if (report.isBlocked()) return Effect.succeed(null);
            final var currencies = Balances.mapCurrencies(source.getCurrencyController(),
                    target.getCurrencyController(), target, report);
            if (currencies == null) return Effect.succeed(null);
            return isolateAll(banks, Balances::describe, bank -> convert(bank, currencies));
        });
    }

    private Effect<@Nullable Void> convert(final Bank bank, final Map<Currency, Currency> currencies) {
        return bank.getWorld().map(world -> target.createBank(bank.getOwner(), bank.getName(), world))
                .orElseGet(() -> target.createBank(bank.getOwner(), bank.getName()))
                .map(targetBank -> {
                    Balances.copy(bank, targetBank, currencies, report);
                    bank.getMembers().forEach(member -> report.expect(targetBank.addMember(member),
                            "Member " + member + " of " + Balances.describe(bank) + " was not added"));
                    return null;
                });
    }
}
