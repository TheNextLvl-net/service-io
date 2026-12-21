package net.thenextlvl.service.plugin.wrapper.service;

import net.milkbowl.vault2.economy.Economy;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyCapability;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.currency.CurrencyController;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.plugin.wrapper.service.model.VaultUnlockedAccount;
import net.thenextlvl.service.plugin.wrapper.service.model.VaultUnlockedCurrencyController;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class VaultUnlockedEconomyServiceWrapper implements EconomyController, Wrapper {
    private final EnumSet<EconomyCapability> capabilities = EnumSet.of(EconomyCapability.MULTI_WORLD);
    private final CurrencyController controller;
    private final Economy economy;
    private final Plugin provider;

    public VaultUnlockedEconomyServiceWrapper(final Economy economy, final Plugin provider) {
        this.controller = new VaultUnlockedCurrencyController(economy, provider);
        this.economy = economy;
        this.provider = provider;
    }

    @Override
    public CurrencyController getCurrencyController() {
        return controller;
    }

    @Override
    public @Unmodifiable Set<Account> getAccounts() {
        return Arrays.stream(provider.getServer().getOfflinePlayers())
                .filter(player -> economy.hasAccount(player.getUniqueId()))
                .map(player -> new VaultUnlockedAccount(null, economy, player.getUniqueId(), provider.getName()))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public @Unmodifiable Set<Account> getAccounts(final World world) {
        return Arrays.stream(provider.getServer().getOfflinePlayers())
                .filter(player -> economy.hasAccount(player.getUniqueId(), world.getName()))
                .map(player -> new VaultUnlockedAccount(world, economy, player.getUniqueId(), provider.getName()))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Optional<Account> getAccount(final OfflinePlayer player) {
        if (!economy.hasAccount(player.getUniqueId())) return Optional.empty();
        return Optional.of(new VaultUnlockedAccount(null, economy, player.getUniqueId(), provider.getName()));
    }

    @Override
    public Optional<Account> getAccount(final OfflinePlayer player, @Nullable final World world) {
        if (world == null) return getAccount(player);
        if (!economy.hasAccount(player.getUniqueId(), world.getName())) return Optional.empty();
        return Optional.of(new VaultUnlockedAccount(world, economy, player.getUniqueId(), provider.getName()));
    }

    @Override
    public Effect<@Unmodifiable Set<Account>> loadAccounts() {
        return Effect.of(this::getAccounts);
    }

    @Override
    public Effect<@Unmodifiable Set<Account>> loadAccounts(final World world) {
        return Effect.of(() -> getAccounts(world));
    }

    @Override
    public Effect<Optional<Account>> loadAccount(final OfflinePlayer player) {
        return Effect.of(() -> getAccount(player));
    }

    @Override
    public Effect<Optional<Account>> loadAccount(final OfflinePlayer player, final World world) {
        return Effect.of(() -> getAccount(player, world));
    }

    @Override
    public Effect<Account> createAccount(final OfflinePlayer player) {
        final var name = accountName(player);
        return Effect.of(() -> economy.createAccount(player.getUniqueId(), name, true)).flatMap(created -> created
                ? Effect.of(() -> getAccount(player).orElseThrow())
                : Effect.fail(Accounts.notCreated(player, null, economy.hasAccount(player.getUniqueId()))));
    }

    @Override
    public Effect<Account> createAccount(final OfflinePlayer player, @Nullable final World world) {
        if (world == null) return createAccount(player);
        final var name = accountName(player);
        return Effect.of(() -> economy.createAccount(player.getUniqueId(), name, world.getName(), true)).flatMap(created -> created
                ? Effect.of(() -> getAccount(player, world).orElseThrow())
                : Effect.fail(Accounts.notCreated(player, world, economy.hasAccount(player.getUniqueId(), world.getName()))));
    }

    private static String accountName(final OfflinePlayer player) {
        final var name = player.getName();
        return name != null ? name : player.getUniqueId().toString().replace("-", "").substring(0, 16);
    }

    @Override
    public Effect<Boolean> deleteAccount(final OfflinePlayer player) {
        return Effect.of(() -> economy.deleteAccount(provider.getName(), player.getUniqueId()));
    }

    @Override
    public Effect<Boolean> deleteAccount(final OfflinePlayer player, final World world) {
        return Effect.succeed(false);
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
    public @Unmodifiable Set<EconomyCapability> getCapabilities() {
        return Set.copyOf(capabilities);
    }

    @Override
    public boolean hasCapabilities(final Collection<EconomyCapability> capabilities) {
        return this.capabilities.containsAll(capabilities);
    }

    @Override
    public boolean hasCapability(final EconomyCapability capability) {
        return capabilities.contains(capability);
    }
}
