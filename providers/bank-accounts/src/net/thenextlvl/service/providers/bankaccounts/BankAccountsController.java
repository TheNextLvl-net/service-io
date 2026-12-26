package net.thenextlvl.service.providers.bankaccounts;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.bank.feature.BankManagement;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import pro.cloudnode.smp.bankaccounts.Account;
import pro.cloudnode.smp.bankaccounts.BankAccounts;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * The personal and business accounts of BankAccounts. Its Vault accounts are left out, because they are what players
 * carry with them.
 */
@DoNotWrap
@NullMarked
public final class BankAccountsController implements BankController, BankManagement {
    private static final int MAX_NAME_LENGTH = 24;

    private final BankAccounts plugin;
    private final ReentrantLock lock = new ReentrantLock();

    public BankAccountsController(final Plugin plugin) {
        this.plugin = (BankAccounts) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "BankAccounts";
    }

    @Override
    public Currency getDefaultCurrency() {
        return new BankAccountsCurrency();
    }

    @Override
    public Effect<Optional<Bank>> getBank(final String id) {
        return Effect.async(() -> findAccount(id).map(this::toBank));
    }

    @Override
    public Effect<Set<Bank>> getBanks() {
        return Effect.async(() -> toBanks(Account.get()));
    }

    @Override
    public Effect<Set<Bank>> getBanks(final UUID player) {
        return Effect.async(() -> toBanks(Account.get(plugin.getServer().getOfflinePlayer(player))));
    }

    /**
     * Creates a business account, because those are the ones with names and every player already gets a personal
     * account.
     */
    @Override
    public Effect<Bank> createBank(final String name, final UUID owner) {
        return Effect.async(() -> {
            if (!isValidName(name)) throw new IllegalArgumentException("BankAccounts does not allow the name: " + name);
            final var player = plugin.getServer().getOfflinePlayer(owner);
            final var account = new Account(player, Account.Type.BUSINESS, name, BigDecimal.ZERO, false);
            account.insert();
            return findAccount(account.id).map(this::toBank)
                    .orElseThrow(() -> new IllegalStateException("BankAccounts could not save a new account"));
        });
    }

    @Override
    public Effect<Boolean> deleteBank(final String id) {
        return locked(() -> {
            final var account = findAccount(id);
            if (account.isEmpty()) return false;
            if (account.get().frozen) throw new IllegalStateException("The account " + id + " is frozen");
            account.get().delete();
            if (findAccount(id).isPresent())
                throw new IllegalStateException("BankAccounts could not delete the account " + id);
            return true;
        });
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(plugin) ? Optional.of(type.cast(plugin)) : Optional.empty();
    }

    /**
     * BankAccounts reads a balance, changes it and writes it back in separate steps, so only one change is made at a
     * time.
     */
    <T> Effect<T> locked(final Callable<T> action) {
        return Effect.async(() -> {
            lock.lock();
            try {
                return action.call();
            } finally {
                lock.unlock();
            }
        });
    }

    Optional<Account> findAccount(final String id) {
        return Account.get(Account.Tag.id(id)).filter(account -> account.type != Account.Type.VAULT);
    }

    private Bank toBank(final Account account) {
        return new BankAccountsBank(this, account);
    }

    private Set<Bank> toBanks(final Account[] accounts) {
        return Arrays.stream(accounts)
                .filter(account -> account.type != Account.Type.VAULT)
                .map(this::toBank)
                .collect(Collectors.toUnmodifiableSet());
    }

    private boolean isValidName(final String name) {
        return !name.isBlank()
                && name.length() <= MAX_NAME_LENGTH
                && name.codePoints().noneMatch(character -> character == '<' || character == '>' || character > 0xFFFF)
                && !plugin.config().disallowedRegex().matcher(name).find();
    }
}
