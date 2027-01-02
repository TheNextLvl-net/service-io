package net.thenextlvl.service.plugin.wrapper.service;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault.economy.Economy;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.bank.feature.BankManagement;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.plugin.wrapper.service.model.WrappedBank;
import net.thenextlvl.service.plugin.wrapper.service.model.WrappedCurrency;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public final class BankServiceWrapper implements BankController, BankManagement, Wrapper {
    private static final Duration DELETION_INTERVAL = Duration.ofMillis(20);
    private static final Duration DELETION_TIMEOUT = Duration.ofSeconds(3);

    private final Economy economy;
    private final Plugin provider;

    public BankServiceWrapper(final Economy economy, final Plugin provider) {
        this.economy = economy;
        this.provider = provider;
    }

    @Override
    public Currency getDefaultCurrency() {
        return new WrappedCurrency(economy);
    }

    @Override
    public Effect<Optional<Bank>> getBank(final String id) {
        return Effect.of(() -> WrappedBank.exists(economy, id)
                ? Optional.of(bank(id, provider.getServer().getOfflinePlayers()))
                : Optional.empty());
    }

    @Override
    public Effect<@Unmodifiable Set<Bank>> getBanks() {
        return Effect.of(() -> {
            final var players = provider.getServer().getOfflinePlayers();
            return economy.getBanks().stream().map(name -> bank(name, players)).collect(Collectors.toUnmodifiableSet());
        });
    }

    @Override
    public Effect<@Unmodifiable Set<Bank>> getBanks(final UUID player) {
        return Effect.of(() -> {
            final var offline = provider.getServer().getOfflinePlayer(player);
            return economy.getBanks().stream().map(name -> bankOf(name, offline))
                    .flatMap(Optional::stream).collect(Collectors.toUnmodifiableSet());
        });
    }

    @Override
    public Effect<Bank> createBank(final String name, final UUID owner) {
        return Effect.of(() -> {
            final var response = economy.createBank(name, provider.getServer().getOfflinePlayer(owner));
            if (!response.transactionSuccess()) throw new IllegalStateException(
                    "Failed to create bank '" + name + "': " + response.errorMessage
            );
            return bank(name, owner);
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * Some economies answer before the bank is gone, so this waits for it.
     */
    @Override
    public Effect<Boolean> deleteBank(final String id) {
        return Effect.defer(() -> {
            if (!WrappedBank.exists(economy, id)) return Effect.succeed(false);
            final var response = economy.deleteBank(id);
            if (!response.transactionSuccess()) throw new IllegalStateException(
                    "Failed to delete bank '" + id + "': " + response.errorMessage
            );
            return Effect.of(() -> !WrappedBank.exists(economy, id))
                    .repeatUntil(deleted -> deleted, DELETION_INTERVAL)
                    .timeout(DELETION_TIMEOUT);
        });
    }

    /**
     * Finds the owner by asking the economy about every known player, since Vault cannot tell who it is.
     */
    private Bank bank(final String name, final OfflinePlayer[] players) {
        return bank(name, Arrays.stream(players)
                .filter(player -> economy.isBankOwner(name, player).transactionSuccess())
                .map(OfflinePlayer::getUniqueId)
                .findFirst().orElse(null));
    }

    private Optional<Bank> bankOf(final String name, final OfflinePlayer player) {
        if (economy.isBankOwner(name, player).transactionSuccess())
            return Optional.of(bank(name, player.getUniqueId()));
        return economy.isBankMember(name, player).transactionSuccess()
                ? Optional.of(bank(name, provider.getServer().getOfflinePlayers()))
                : Optional.empty();
    }

    private Bank bank(final String name, @Nullable final UUID owner) {
        return new WrappedBank(this, economy, provider.getServer(), name, owner);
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
