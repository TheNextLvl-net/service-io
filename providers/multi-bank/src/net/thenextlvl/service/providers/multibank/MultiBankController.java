package net.thenextlvl.service.providers.multibank;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.bank.feature.BankManagement;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import pt.henrique.multibank.MultiBank;
import pt.henrique.multibank.api.MultiBankApi;
import pt.henrique.multibank.model.Account;
import pt.henrique.multibank.model.AccountType;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The accounts players can spend from. Savings accounts, whose money is locked by MultiBank, and the accounts of the
 * server itself are left out.
 */
@DoNotWrap
@NullMarked
public final class MultiBankController implements BankController, BankManagement {
    private final MultiBank plugin;

    public MultiBankController(final Plugin plugin) {
        this.plugin = (MultiBank) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "MultiBank";
    }

    @Override
    public Currency getDefaultCurrency() {
        return new MultiBankCurrency(plugin);
    }

    @Override
    public Effect<Optional<Bank>> getBank(final String id) {
        return findAccount(id).map(account -> account.map(this::toBank));
    }

    @Override
    public Effect<Set<Bank>> getBanks() {
        return Effect.fromFuture(() -> plugin.getAccountRepo().getTopBalances(Integer.MAX_VALUE, 0, "all"))
                .map(this::toBanks);
    }

    @Override
    public Effect<Set<Bank>> getBanks(final UUID player) {
        return Effect.fromFuture(() -> plugin.getApi().listAccounts(player)).map(this::toBanks);
    }

    @Override
    public Effect<Bank> createBank(final String name, final UUID owner) {
        return Effect.defer(() -> {
            if (name.isBlank()) return Effect.fail(new IllegalArgumentException("The name of a bank cannot be blank"));
            return Effect.fromFuture(() -> plugin.getApi().createGroupAccount(owner, name))
                    .flatMap(this::findAccount)
                    .map(account -> toBank(account.orElseThrow()));
        }).uninterruptible();
    }

    /**
     * Only group accounts can be deleted: MultiBank creates personal accounts again with a new starting balance, and
     * faction accounts belong to their faction.
     */
    @Override
    public Effect<Boolean> deleteBank(final String id) {
        return findAccount(id).flatMap(found -> {
            if (found.isEmpty()) return Effect.succeed(false);
            final var account = found.get();
            if (account.getType() != AccountType.GROUP)
                return Effect.fail(
                        new IllegalStateException("Accounts of type " + account.getType() + " cannot be deleted")
                );
            if (account.isFrozen())
                return Effect.fail(new IllegalStateException("The account " + id + " is frozen"));
            return Effect.fromFuture(() -> plugin.getAccountRepo().deleteAccount(id)).map(ignored -> true);
        });
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        if (type.isInstance(plugin)) return Optional.of(type.cast(plugin));
        return type == MultiBankApi.class ? Optional.of(type.cast(plugin.getApi())) : Optional.empty();
    }

    MultiBank plugin() {
        return plugin;
    }

    Effect<Optional<Account>> findAccount(final String id) {
        return Effect.fromFuture(() -> plugin.getApi().getAccountById(id))
                .map(account -> account.filter(found -> found.getType().isPlayerSpendable()));
    }

    private Bank toBank(final Account account) {
        return new MultiBankBank(this, account);
    }

    private Set<Bank> toBanks(final Collection<Account> accounts) {
        return accounts.stream()
                .filter(account -> account.getType().isPlayerSpendable())
                .map(this::toBank)
                .collect(Collectors.toUnmodifiableSet());
    }
}
