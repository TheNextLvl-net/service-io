package net.thenextlvl.service.plugin.wrapper.service;

import net.milkbowl.vault.economy.Economy;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.plugin.wrapper.service.model.Accounts;
import net.thenextlvl.service.plugin.wrapper.service.model.WrappedAccount;
import net.thenextlvl.service.plugin.wrapper.service.model.WrappedCurrency;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class EconomyServiceWrapper implements EconomyController, AccountCreation, Wrapper {
    private final Economy economy;
    private final Plugin provider;

    public EconomyServiceWrapper(final Economy economy, final Plugin provider) {
        this.economy = economy;
        this.provider = provider;
    }

    @Override
    public Currency getDefaultCurrency() {
        return new WrappedCurrency(economy);
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return getAccount(provider.getServer().getOfflinePlayer(owner));
    }

    @Override
    public PlayerAccount getAccount(final OfflinePlayer player) {
        return new WrappedAccount(this, economy, player);
    }

    @Override
    public Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.async(() -> Arrays.stream(provider.getServer().getOfflinePlayers())
                .filter(economy::hasAccount)
                .map(this::getAccount)
                .collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Effect<Boolean> createAccount(final UUID owner, final String name) {
        return Effect.of(() -> {
            final var player = Accounts.named(provider.getServer().getOfflinePlayer(owner), name);
            if (economy.hasAccount(player)) return false;
            if (economy.createPlayerAccount(player)) return true;
            throw Accounts.notCreated(owner);
        });
    }

    @Override
    public Plugin getPlugin() {
        return provider;
    }

    @Override
    public String getName() {
        return economy.getName() + " (Vault)";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(economy) ? Optional.of(type.cast(economy)) : Optional.empty();
    }
}
