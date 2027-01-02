package net.thenextlvl.service.providers.ezeconomy;

import com.skyblockexp.ezeconomy.api.storage.StorageProvider;
import com.skyblockexp.ezeconomy.core.EzEconomyPlugin;
import dev.nonswag.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.bank.feature.BankManagement;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Banks of EzEconomy, which are identified by their name. There are none while banking is disabled in its
 * configuration.
 */
@DoNotWrap
@NullMarked
public final class EzBankController implements BankController, BankManagement {
    private final EzEconomyPlugin plugin;
    private final ReentrantLock creationLock = new ReentrantLock();

    public EzBankController(final Plugin plugin) {
        this.plugin = (EzEconomyPlugin) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "EzEconomy";
    }

    @Override
    public Currency getDefaultCurrency() {
        return EzCurrency.getDefault(plugin);
    }

    @Override
    public @Unmodifiable Set<Currency> getCurrencies() {
        return EzCurrency.getAll(plugin);
    }

    @Override
    public Effect<Optional<Bank>> getBank(final String id) {
        return Effect.async(() -> {
            final var storage = EzStorage.get(plugin);
            return bankExists(storage, id) ? Optional.of(toBank(id, findOwner(storage, id))) : Optional.empty();
        });
    }

    @Override
    public Effect<Set<Bank>> getBanks() {
        return Effect.async(() -> {
            if (!isEnabled()) return Set.of();
            final var storage = EzStorage.get(plugin);
            return storage.getBanks().stream()
                    .map(name -> toBank(name, findOwner(storage, name)))
                    .collect(Collectors.toUnmodifiableSet());
        });
    }

    @Override
    public Effect<Set<Bank>> getBanks(final UUID player) {
        return Effect.async(() -> {
            if (!isEnabled()) return Set.of();
            final var storage = EzStorage.get(plugin);
            return storage.getBanks().stream().<Bank>mapMulti((name, banks) -> {
                if (storage.isBankOwner(name, player)) banks.accept(toBank(name, Optional.of(player)));
                else if (storage.isBankMember(name, player)) banks.accept(toBank(name, findOwner(storage, name)));
            }).collect(Collectors.toUnmodifiableSet());
        });
    }

    @Override
    public Effect<Bank> createBank(final String name, final UUID owner) {
        return Effect.async(() -> {
            if (!isEnabled()) throw new IllegalStateException("Banking is disabled in the configuration of EzEconomy");
            if (name.isBlank() || name.contains("."))
                throw new IllegalArgumentException("The name of a bank cannot be blank or contain dots: " + name);
            final var storage = EzStorage.get(plugin);
            creationLock.lock();
            try {
                if (bankExists(storage, name) || !storage.createBank(name, owner) || !bankExists(storage, name))
                    throw new IllegalStateException("The bank " + name + " already exists or could not be saved");
                return toBank(name, Optional.of(owner));
            } finally {
                creationLock.unlock();
            }
        });
    }

    @Override
    public Effect<Boolean> deleteBank(final String id) {
        return Effect.async(() -> {
            final var storage = EzStorage.get(plugin);
            if (!bankExists(storage, id)) return false;
            storage.deleteBank(id);
            if (bankExists(storage, id)) throw new IllegalStateException("EzEconomy could not delete the bank " + id);
            return true;
        });
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(plugin, plugin.getStorage()).filter(type::isInstance).map(type::cast).findFirst();
    }

    EzEconomyPlugin plugin() {
        return plugin;
    }

    boolean isEnabled() {
        return plugin.getConfig().getBoolean("banking.enabled", true);
    }

    /**
     * The file storage uses the name as part of a path, so with a dot in it, it would find things that are not banks.
     */
    boolean bankExists(final StorageProvider storage, final String name) {
        if (!isEnabled()) return false;
        return name.isBlank() || name.contains(".") ? storage.getBanks().contains(name) : storage.bankExists(name);
    }

    /**
     * EzEconomy only tells whether a given player is the owner. Its databases list the owner as a member, its file
     * storage does not, so the owner stays unknown there.
     */
    private static Optional<UUID> findOwner(final StorageProvider storage, final String name) {
        return storage.getBankMembers(name).stream().filter(member -> storage.isBankOwner(name, member)).findFirst();
    }

    private Bank toBank(final String name, final Optional<UUID> owner) {
        return new EzBank(this, name, owner);
    }
}
