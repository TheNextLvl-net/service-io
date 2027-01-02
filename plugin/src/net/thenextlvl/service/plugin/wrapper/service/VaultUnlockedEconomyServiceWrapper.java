package net.thenextlvl.service.plugin.wrapper.service;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault2.economy.Economy;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.AccountDeletion;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.plugin.wrapper.service.model.VaultUnlockedAccount;
import net.thenextlvl.service.plugin.wrapper.service.model.VaultUnlockedCurrency;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class VaultUnlockedEconomyServiceWrapper
        implements EconomyController, AccountCreation, AccountDeletion, Wrapper {
    private final Economy economy;
    private final Plugin provider;

    public VaultUnlockedEconomyServiceWrapper(final Economy economy, final Plugin provider) {
        this.economy = economy;
        this.provider = provider;
    }

    @Override
    public Currency getDefaultCurrency() {
        return currency(economy.getDefaultCurrency(provider.getName()));
    }

    @Override
    public @Unmodifiable Set<Currency> getCurrencies() {
        return economy.currencies().stream().map(this::currency).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Optional<Currency> getCurrency(final String name) {
        return economy.hasCurrency(name) ? Optional.of(currency(name)) : Optional.empty();
    }

    private Currency currency(final String name) {
        return new VaultUnlockedCurrency(economy, name, provider.getName());
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new VaultUnlockedAccount(this, economy, owner, provider.getName());
    }

    @Override
    public Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.async(() -> Arrays.stream(provider.getServer().getOfflinePlayers())
                .filter(player -> economy.hasAccount(player.getUniqueId()))
                .map(this::getAccount)
                .collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Effect<Boolean> createAccount(final OfflinePlayer player) {
        final var owner = player.getUniqueId();
        return exists(owner).flatMap(exists -> {
            if (exists) return Effect.succeed(false);
            final var name = player.getName();
            if (name == null) return Effect.fail(new IllegalStateException(
                    "VaultUnlocked needs a name to create an account, but the server does not know the one of " + owner
            ));
            return economy.async().map(async -> Effect.fromFuture(() -> async.createAccount(owner, name, true)))
                    .orElseGet(() -> Effect.of(() -> economy.createAccount(owner, name, true)))
                    .tap(created -> {
                        if (!created)
                            throw new IllegalStateException("The economy refused to create an account for " + owner);
                    });
        });
    }

    @Override
    public Effect<Boolean> deleteAccount(final UUID owner) {
        return exists(owner).flatMap(exists -> {
            if (!exists) return Effect.succeed(false);
            return economy.async().map(async -> Effect.fromFuture(() -> async.deleteAccount(provider.getName(), owner)))
                    .orElseGet(() -> Effect.of(() -> economy.deleteAccount(provider.getName(), owner)))
                    .tap(deleted -> {
                        if (!deleted)
                            throw new IllegalStateException("The economy refused to delete the account of " + owner);
                    });
        });
    }

    private Effect<Boolean> exists(final UUID owner) {
        return Effect.defer(() -> getAccount(owner).exists());
    }

    @Override
    public Plugin getPlugin() {
        return provider;
    }

    @Override
    public String getName() {
        return economy.getName() + " (VaultUnlocked)";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(economy) ? Optional.of(type.cast(economy)) : Optional.empty();
    }
}
