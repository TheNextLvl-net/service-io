package net.thenextlvl.service.providers.totaleconomy;

import com.ericgrandt.totaleconomy.api.service.EconomyService;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The economy of TotalEconomy, which queries its database for everything but the currencies.
 */
@DoNotWrap
@NullMarked
public final class TotalEconomyController implements EconomyController, AccountCreation {
    private final Plugin plugin;
    private final EconomyService<?> service;

    public TotalEconomyController(final Plugin plugin) {
        final var service = plugin.getServer().getServicesManager().load(EconomyService.class);
        if (service == null) throw new IllegalStateException("TotalEconomy did not register its economy service");
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "TotalEconomy";
    }

    @Override
    public Currency getDefaultCurrency() {
        final var currency = service.getDefaultCurrency();
        if (currency == null) throw new IllegalStateException("TotalEconomy has no default currency");
        return new TotalEconomyCurrency(currency);
    }

    @Override
    public @Unmodifiable Set<Currency> getCurrencies() {
        return service.getSupportedCurrencies().values().stream()
                .map(TotalEconomyCurrency::new)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Optional<Currency> getCurrency(final String name) {
        return Optional.ofNullable(service.getSupportedCurrencies().get(name)).map(TotalEconomyCurrency::new);
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new TotalEconomyAccount(this, service, owner);
    }

    /**
     * Checks one player after another, because each check needs a connection of TotalEconomy's small pool.
     */
    @Override
    public Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.async(() -> Arrays.stream(plugin.getServer().getOfflinePlayers())
                .map(player -> new TotalEconomyAccount(this, service, player.getUniqueId()))
                .filter(TotalEconomyAccount::isPresent)
                .collect(Collectors.toUnmodifiableSet()));
    }

    /**
     * TotalEconomy has an account for each currency. This creates the ones the player does not have yet, and counts as
     * creating the account if there was none before.
     */
    @Override
    public Effect<Boolean> createAccount(final OfflinePlayer player) {
        return Effect.async(() -> new TotalEconomyAccount(this, service, player.getUniqueId()).create());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(service) ? Optional.of(type.cast(service)) : Optional.empty();
    }
}
