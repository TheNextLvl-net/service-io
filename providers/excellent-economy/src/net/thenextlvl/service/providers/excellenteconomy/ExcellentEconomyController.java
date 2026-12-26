package net.thenextlvl.service.providers.excellenteconomy;

import com.google.common.util.concurrent.Striped;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.Leaderboard;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import su.nightexpress.excellenteconomy.api.ExcellentEconomyAPI;
import su.nightexpress.excellenteconomy.api.currency.ExcellentCurrency;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.Lock;
import java.util.stream.Collectors;

@NullMarked
@DoNotWrap
public final class ExcellentEconomyController implements EconomyController, Leaderboard {
    private final Striped<Lock> locks = Striped.lazyWeakLock(1024);
    private final Plugin plugin;

    public ExcellentEconomyController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return plugin.getName();
    }

    /**
     * Only the currency that is configured for Vault is the primary one, and there does not have to be any. The first
     * currency by id is the default then.
     */
    @Override
    public Currency getDefaultCurrency() {
        final var api = api();
        return api.currencyRegistry().findPrimary()
                .or(() -> api.getCurrencies().stream().min(Comparator.comparing(ExcellentCurrency::getId)))
                .map(this::currency)
                .orElseThrow(() -> new IllegalStateException(getName() + " has no currencies"));
    }

    @Override
    public @Unmodifiable Set<Currency> getCurrencies() {
        return api().getCurrencies().stream().map(this::currency).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new ExcellentEconomyAccount(this, owner);
    }

    @Override
    public Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.async(() -> api().userManager().getAll().stream()
                .map(user -> getAccount(user.getId()))
                .collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Effect<@Unmodifiable List<RankedAccount>> getTopAccounts(final Currency currency, final int offset, final int limit) {
        if (offset < 0) throw new IllegalArgumentException("The offset cannot be negative");
        if (limit < 0) throw new IllegalArgumentException("The limit cannot be negative");
        return Effect.of(() -> api().topManager()
                .flatMap(tops -> currency.unwrap(ExcellentCurrency.class).map(tops::getTopEntries))
                .orElseGet(List::of).stream()
                .skip(offset).limit(limit)
                .map(entry -> new RankedAccount(entry.getPlayerId(), BigDecimal.valueOf(entry.getBalance())))
                .toList());
    }

    /**
     * The leaderboard module of the plugin can be disabled.
     */
    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == Leaderboard.class && findApi().flatMap(ExcellentEconomyAPI::topManager).isEmpty())
            return Optional.empty();
        return EconomyController.super.getFeature(type);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return findApi().filter(type::isInstance).map(type::cast);
    }

    /**
     * The plugin replaces its API when it reloads, so it is looked up every time.
     */
    Optional<ExcellentEconomyAPI> findApi() {
        return Optional.ofNullable(plugin.getServer().getServicesManager().load(ExcellentEconomyAPI.class));
    }

    ExcellentEconomyAPI api() {
        return findApi().orElseThrow(() -> new IllegalStateException(getName() + " is not enabled"));
    }

    Lock lock(final UUID owner) {
        return locks.get(owner);
    }

    private Currency currency(final ExcellentCurrency currency) {
        return new ExcellentEconomyCurrency(this, currency.getId());
    }
}
