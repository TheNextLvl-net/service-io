package net.thenextlvl.service.providers.theneweconomy;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.bank.feature.BankManagement;
import net.tnemc.core.TNECore;
import net.tnemc.core.account.SharedAccount;
import net.tnemc.core.account.shared.MemberPermissions;
import net.tnemc.plugincore.core.id.UUIDPair;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Banks are the shared accounts of TheNewEconomy that have an owner.
 */
@DoNotWrap
@NullMarked
public final class TNEBankController implements BankController, TNECurrencyProvider, BankManagement {
    private final Object creation = new Object();
    private final Plugin plugin;

    public TNEBankController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "TheNewEconomy";
    }

    @Override
    public Effect<Optional<Bank>> getBank(final String id) {
        return Effect.of(() -> parse(id).flatMap(Accounts::findBank).map(account -> new TNEBank(this, account)));
    }

    @Override
    public Effect<Set<Bank>> getBanks() {
        return findBanks(account -> true);
    }

    @Override
    public Effect<Set<Bank>> getBanks(final UUID player) {
        return findBanks(account -> TNEBank.belongsTo(account, player));
    }

    /**
     * {@inheritDoc}
     * <p>
     * Names are unique among all accounts, players included, because TheNewEconomy also finds accounts by name. The
     * owner is given the ownership permission too, since the YAML storage forgets who the owner of an account is.
     */
    @Override
    public Effect<Bank> createBank(final String name, final UUID owner) {
        return Effect.async(() -> {
            if (name.isBlank()) throw new IllegalArgumentException("The name of a bank cannot be blank");
            synchronized (creation) {
                final var accounts = TNECore.eco().account();
                if (accounts.findAccount(name).isPresent()
                        || Accounts.all().anyMatch(account -> name.equalsIgnoreCase(account.getName())))
                    throw new IllegalStateException("There already is an account named " + name);
                final var account = new SharedAccount(UUID.randomUUID(), name, owner);
                final var id = account.getIdentifier();
                account.addPermission(owner, MemberPermissions.OWNERSHIP, true);
                accounts.getAccounts().put(id.toString(), account);
                accounts.uuidProvider().store(new UUIDPair(id, name));
                TNECore.instance().storage().store(account, id.toString());
                return new TNEBank(this, account);
            }
        });
    }

    @Override
    public Effect<Boolean> deleteBank(final String id) {
        return Effect.async(() -> {
            final var bank = parse(id).flatMap(Accounts::findBank);
            return bank.isPresent() && Accounts.delete(bank.get().getIdentifier());
        });
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(TNECore.instance(), TNECore.api(), TNECore.eco())
                .filter(type::isInstance).map(type::cast).findFirst();
    }

    private Effect<Set<Bank>> findBanks(final Predicate<SharedAccount> filter) {
        return Effect.of(() -> Accounts.all()
                .filter(Accounts::isBank)
                .map(SharedAccount.class::cast)
                .filter(filter)
                .map(account -> new TNEBank(this, account))
                .collect(Collectors.toUnmodifiableSet()));
    }

    private static Optional<UUID> parse(final String id) {
        try {
            return Optional.of(UUID.fromString(id));
        } catch (final IllegalArgumentException ignored) {
            return Optional.empty();
        }
    }
}
