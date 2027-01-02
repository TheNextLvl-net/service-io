package net.thenextlvl.service.providers.ezeconomy;

import com.skyblockexp.ezeconomy.api.ledger.LedgerCategory;
import com.skyblockexp.ezeconomy.api.ledger.LedgerEntry;
import com.skyblockexp.ezeconomy.api.ledger.LedgerQuery;
import com.skyblockexp.ezeconomy.core.EzEconomyPlugin;
import dev.nonswag.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.Leaderboard;
import net.thenextlvl.service.economy.feature.TransactionHistory;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@DoNotWrap
@NullMarked
public final class EzEconomyController implements EconomyController, Leaderboard, TransactionHistory {
    private final EzEconomyPlugin plugin;

    public EzEconomyController(final Plugin plugin) {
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
    public PlayerAccount getAccount(final UUID owner) {
        return new EzAccount(this, plugin, owner);
    }

    @Override
    public Effect<Set<PlayerAccount>> getAccounts() {
        return Effect.async(() -> {
            final var storage = EzStorage.get(plugin);
            return getCurrencies().stream()
                    .flatMap(currency -> storage.getAllBalances(currency.getName()).keySet().stream())
                    .distinct()
                    .map(this::getAccount)
                    .collect(Collectors.toUnmodifiableSet());
        });
    }

    /**
     * The history can be turned off in the configuration of EzEconomy.
     */
    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == TransactionHistory.class && !plugin.getLedgerService().isEnabled()) return Optional.empty();
        return EconomyController.super.getFeature(type);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(plugin, plugin.getStorage()).filter(type::isInstance).map(type::cast).findFirst();
    }

    @Override
    public Effect<List<RankedAccount>> getTopAccounts(final Currency currency, final int offset, final int limit) {
        if (offset < 0 || limit < 0) throw new IllegalArgumentException("The offset and the limit cannot be negative");
        return Effect.async(() -> {
            if (!getCurrencies().contains(currency)) return List.of();
            return EzStorage.get(plugin).getAllBalances(currency.getName()).entrySet().stream()
                    .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                    .skip(offset)
                    .limit(limit)
                    .map(entry -> new RankedAccount(entry.getKey(), BigDecimal.valueOf(entry.getValue())))
                    .toList();
        });
    }

    @Override
    public Effect<List<HistoryEntry>> getTransactions(final UUID owner, final int limit) {
        if (limit < 0) throw new IllegalArgumentException("The limit cannot be negative");
        if (limit == 0) return Effect.succeed(List.of());
        return loadTransactions(owner, new LedgerQuery(null, null, 1, limit), limit, List.of()).thenAsync(entries -> {
            final var players = new HashMap<String, Optional<UUID>>();
            return entries.stream().limit(limit).map(entry -> toEntry(entry, players)).toList();
        });
    }

    private Effect<List<LedgerEntry>> loadTransactions(
            final UUID owner, final LedgerQuery query, final int limit, final List<LedgerEntry> previous
    ) {
        return Effect.fromFuture(() -> plugin.getLedgerService().query(owner, query)).flatMap(page -> {
            final var entries = Stream.concat(previous.stream(), page.getEntries().stream()).toList();
            return page.hasNext() && entries.size() < limit
                    ? loadTransactions(owner, query.withPage(query.getPage() + 1), limit, entries)
                    : Effect.succeed(entries);
        });
    }

    private HistoryEntry toEntry(final LedgerEntry entry, final Map<String, Optional<UUID>> players) {
        final var currency = getCurrencies().stream()
                .filter(known -> known.getName().equalsIgnoreCase(entry.getCurrency()))
                .findFirst()
                .orElseGet(() -> new EzCurrency(plugin, entry.getCurrency()));
        final var counterparty = Optional.ofNullable(entry.getCounterparty());
        return new HistoryEntry(
                Instant.ofEpochMilli(entry.getTimestamp()), currency, entry.getAmount(),
                counterparty.filter(name -> entry.getCategory() == LedgerCategory.PAY)
                        .flatMap(name -> players.computeIfAbsent(name, this::findPlayer)),
                Optional.ofNullable(entry.getDetails()).or(() -> counterparty)
        );
    }

    private Optional<UUID> findPlayer(final String name) {
        return Optional.ofNullable(EzStorage.get(plugin).resolvePlayerByName(name));
    }
}
