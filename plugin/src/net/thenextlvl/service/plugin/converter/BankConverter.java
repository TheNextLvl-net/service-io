package net.thenextlvl.service.plugin.converter;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.bank.feature.BankManagement;
import net.thenextlvl.service.economy.bank.feature.BankMembers;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Set;

public final class BankConverter extends Converter<BankController> {
    public BankConverter(final Plugin plugin, final BankController source, final BankController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return source.getBanks().flatMap(banks -> {
            final var management = target.getFeature(BankManagement.class);
            if (management.isEmpty()) report.block(target.getName() + " does not allow other plugins to create banks");
            final var currencies = Balances.mapCurrencies(source, target, report);
            if (currencies == null || management.isEmpty()) return Effect.succeed(null);
            return target.getBanks().flatMap(existing -> isolateAll(banks, Balances::describe,
                    bank -> convert(bank, management.get(), currencies, existing)));
        });
    }

    /**
     * Leaves out banks that exist in the target, so that converting again does not duplicate them.
     */
    private Effect<@Nullable Void> convert(
            final Bank bank, final BankManagement management,
            final Map<Currency, Currency> currencies, final Set<Bank> existing
    ) {
        final var owner = bank.getOwner().orElseThrow(() -> new IllegalStateException("the owner is unknown"));
        if (existing.stream().anyMatch(
                other -> other.getName().equals(bank.getName()) && other.getOwner().filter(owner::equals).isPresent()
        )) {
            report.warn(Balances.describe(bank)
                    + " was not copied, its owner already has a bank with this name in " + target.getName());
            return Effect.succeed(null);
        }
        return management.createBank(bank.getName(), owner).flatMap(created ->
                Balances.copy(bank, created, currencies, report).andThen(copyMembers(bank, created)));
    }

    private Effect<@Nullable Void> copyMembers(final Bank bank, final Bank created) {
        final var members = bank.getFeature(BankMembers.class);
        if (members.isEmpty()) {
            report.warn("If " + Balances.describe(bank) + " has members, they were not copied, " + source.getName()
                    + " cannot list them");
            return Effect.succeed(null);
        }
        return members.get().getMembers().flatMap(all -> {
            if (all.isEmpty()) return Effect.succeed(null);
            final var target = created.getFeature(BankMembers.class);
            if (target.isEmpty()) {
                report.warn("The members of " + Balances.describe(bank)
                        + " were not copied, the target does not support members");
                return Effect.succeed(null);
            }
            return isolateAll(
                    all, member -> "member " + member + " of " + Balances.describe(bank), target.get()::addMember
            );
        });
    }
}
