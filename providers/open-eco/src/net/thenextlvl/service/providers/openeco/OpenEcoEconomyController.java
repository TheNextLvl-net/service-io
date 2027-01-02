package net.thenextlvl.service.providers.openeco;

import dev.alexisbinh.openeco.api.AccountSnapshot;
import dev.alexisbinh.openeco.api.OpenEcoApi;
import dev.alexisbinh.openeco.api.TransactionSnapshot;
import dev.nonswag.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.Services;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.AccountDeletion;
import net.thenextlvl.service.economy.feature.Leaderboard;
import net.thenextlvl.service.economy.feature.TransactionHistory;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Creating, deleting and changing accounts calls events on the server thread. OpenEco blocks callers on other threads
 * until that happened, so accounts are loaded asynchronously and then changed on the server thread.
 */
@NullMarked
@DoNotWrap
public final class OpenEcoEconomyController
        implements EconomyController, AccountCreation, AccountDeletion, Leaderboard, TransactionHistory {
    private final Plugin plugin;

    public OpenEcoEconomyController(final Plugin plugin) {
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

    @Override
    public Currency getDefaultCurrency() {
        return new OpenEcoCurrency(this, api().getCurrencyInfo().id());
    }

    @Override
    public @Unmodifiable Set<Currency> getCurrencies() {
        return api().getCurrencies().stream()
                .map(currency -> new OpenEcoCurrency(this, currency.id()))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new OpenEcoAccount(this, owner);
    }

    @Override
    public Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.async(() -> api().getUUIDNameMap().keySet().stream()
                .map(this::getAccount)
                .collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Effect<Boolean> createAccount(final OfflinePlayer player) {
        return Effect.async(() -> api().hasAccount(player.getUniqueId())).flatMap(exists -> exists
                ? Effect.succeed(false)
                : Effect.sync(() -> create(player)));
    }

    private boolean create(final OfflinePlayer player) {
        final var owner = player.getUniqueId();
        final var name = player.getName();
        if (name == null) throw new IllegalStateException(
                "openeco needs a name to create an account, but the server does not know the one of " + owner
        );
        final var result = api().createAccount(owner, name);
        return switch (result.status()) {
            case CREATED -> true;
            case ALREADY_EXISTS -> false;
            default -> throw new IllegalStateException("The account of " + name + " was not created: "
                    + (result.message() != null ? result.message() : result.status()));
        };
    }

    @Override
    public Effect<Boolean> deleteAccount(final UUID owner) {
        return Effect.async(() -> api().hasAccount(owner)).flatMap(exists -> exists
                ? Effect.sync(() -> delete(owner))
                : Effect.succeed(false));
    }

    private boolean delete(final UUID owner) {
        final var result = api().deleteAccount(owner);
        return switch (result.status()) {
            case DELETED -> true;
            case NOT_FOUND -> false;
            default -> throw new IllegalStateException("The account of " + owner + " was not deleted: "
                    + (result.message() != null ? result.message() : result.status()));
        };
    }

    @Override
    public Effect<@Unmodifiable List<RankedAccount>> getTopAccounts(
            final Currency currency, final int offset, final int limit
    ) {
        if (offset < 0) throw new IllegalArgumentException("The offset cannot be negative");
        if (limit < 0) throw new IllegalArgumentException("The limit cannot be negative");
        return Effect.async(() -> {
            if (limit == 0 || !getCurrencies().contains(currency)) return List.of();
            return topAccounts(currency.getName(), offset, limit)
                    .map(account -> new RankedAccount(account.id(), account.balance()))
                    .toList();
        });
    }

    private Stream<AccountSnapshot> topAccounts(final String currency, final int offset, final int limit) {
        final var size = pageSize(offset, limit);
        return api().getTopAccounts(offset / size + 1, size, currency).entries().stream()
                .skip(offset % size)
                .limit(limit);
    }

    /**
     * OpenEco only returns whole pages. Returns the size of the smallest pages of which a single one has all the
     * accounts, so that they come from the same ranking and few others are loaded.
     */
    private static int pageSize(final int offset, final int limit) {
        final var end = (long) offset + limit;
        for (var page = offset / limit; page > 0; page--) {
            final var size = Math.ceilDiv(end, page + 1);
            if (page * size <= offset) return (int) size;
        }
        return (int) Math.min(Integer.MAX_VALUE, end);
    }

    /**
     * OpenEco only returns the history of one currency at a time.
     */
    @Override
    public Effect<@Unmodifiable List<HistoryEntry>> getTransactions(final UUID owner, final int limit) {
        if (limit < 0) throw new IllegalArgumentException("The limit cannot be negative");
        return Effect.async(() -> {
            if (limit == 0) return List.of();
            return getCurrencies().stream()
                    .flatMap(currency -> api().getHistory(owner, currency.getName(), 1, limit).entries().stream()
                            .map(transaction -> entry(currency, transaction)))
                    .sorted(Comparator.comparing(HistoryEntry::time).reversed())
                    .limit(limit)
                    .toList();
        });
    }

    private static HistoryEntry entry(final Currency currency, final TransactionSnapshot transaction) {
        return new HistoryEntry(
                Instant.ofEpochMilli(transaction.timestamp()), currency,
                transaction.balanceAfter().subtract(transaction.balanceBefore()),
                Optional.ofNullable(transaction.counterpartId()),
                Optional.ofNullable(transaction.note()).or(() -> Optional.ofNullable(transaction.source()))
        );
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return findApi().filter(type::isInstance).map(type::cast);
    }

    Optional<OpenEcoApi> findApi() {
        return Services.find(OpenEcoApi.class);
    }

    OpenEcoApi api() {
        return findApi().orElseThrow(() -> new IllegalStateException(getName() + " is not enabled"));
    }
}
