package net.thenextlvl.service.providers.zessentials;

import com.google.common.util.concurrent.Striped;
import fr.maxlego08.essentials.api.EssentialsPlugin;
import fr.maxlego08.essentials.api.dto.EconomyTransactionDTO;
import fr.maxlego08.essentials.api.economy.Economy;
import fr.maxlego08.essentials.api.economy.EconomyManager;
import fr.maxlego08.essentials.api.storage.IStorage;
import fr.maxlego08.essentials.api.storage.StorageType;
import net.thenextlvl.effect.Effect;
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

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.Lock;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@NullMarked
@DoNotWrap
public final class ZEssentialsEconomyController implements EconomyController, Leaderboard, TransactionHistory {
    private static final String NO_REASON = "No reason";

    private final Striped<Lock> locks = Striped.lazyWeakLock(1024);
    private final EssentialsPlugin plugin;

    public ZEssentialsEconomyController(final Plugin plugin) {
        this.plugin = (EssentialsPlugin) plugin;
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
        final var economy = manager().getDefaultEconomy();
        if (economy != null) return currency(economy);
        return manager().getEconomies().stream().findFirst().map(this::currency)
                .orElseThrow(() -> new IllegalStateException(getName() + " has no economies"));
    }

    @Override
    public @Unmodifiable Set<Currency> getCurrencies() {
        return manager().getEconomies().stream().map(this::currency).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new ZEssentialsAccount(this, owner);
    }

    /**
     * The ranking of the database contains every player, also those without a balance.
     */
    @Override
    public Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.defer(() -> {
            if (!isDatabase()) return EconomyController.super.getAccounts();
            return Effect.async(() -> getDefaultCurrency().unwrap(Economy.class)
                    .map(economy -> storage().getEconomyRanking(economy)).orElseGet(List::of).stream()
                    .map(ranking -> getAccount(ranking.unique_id()))
                    .collect(Collectors.toUnmodifiableSet()));
        });
    }

    /**
     * The leaderboard of the plugin can be disabled and is only calculated some time after the start, the database is
     * asked until then.
     */
    @Override
    public Effect<@Unmodifiable List<RankedAccount>> getTopAccounts(
            final Currency currency, final int offset, final int limit
    ) {
        if (offset < 0) throw new IllegalArgumentException("The offset cannot be negative");
        if (limit < 0) throw new IllegalArgumentException("The limit cannot be negative");
        return Effect.async(() -> currency.unwrap(Economy.class).stream()
                .flatMap(this::ranking)
                .skip(offset).limit(limit)
                .toList());
    }

    private Stream<RankedAccount> ranking(final Economy economy) {
        final var leaderboard = manager().getBaltop(economy);
        if (leaderboard != null) return leaderboard.getUsers().stream()
                .map(user -> new RankedAccount(user.getUniqueId(), user.getAmount()));
        return storage().getEconomyRanking(economy).stream()
                .map(user -> new RankedAccount(user.unique_id(), user.amount()));
    }

    /**
     * Transactions are written to the database in batches, so the latest ones can be missing.
     */
    @Override
    public Effect<@Unmodifiable List<HistoryEntry>> getTransactions(final UUID owner, final int limit) {
        if (limit < 0) throw new IllegalArgumentException("The limit cannot be negative");
        return Effect.async(() -> getCurrencies().stream()
                .flatMap(currency -> transactions(owner, currency))
                .sorted(Comparator.comparing(HistoryEntry::time).reversed())
                .limit(limit)
                .toList());
    }

    private Stream<HistoryEntry> transactions(final UUID owner, final Currency currency) {
        return currency.unwrap(Economy.class).stream().flatMap(economy -> {
            final var transactions = new ArrayList<>(storage().getTransactions(owner, economy));
            Collections.reverse(transactions);
            return transactions.stream().map(transaction -> entry(currency, transaction));
        });
    }

    private HistoryEntry entry(final Currency currency, final EconomyTransactionDTO transaction) {
        return new HistoryEntry(
                Instant.ofEpochMilli(transaction.created_at().getTime()), currency, transaction.amount(),
                Optional.ofNullable(transaction.from_unique_id())
                        .filter(from -> !from.equals(plugin.getConsoleUniqueId()))
                        .filter(from -> !from.equals(transaction.to_unique_id())),
                Optional.ofNullable(transaction.reason()).filter(reason -> !reason.equals(NO_REASON))
        );
    }

    /**
     * The JSON storage has neither rankings nor transactions.
     */
    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if ((type == Leaderboard.class || type == TransactionHistory.class) && !isDatabase()) return Optional.empty();
        return EconomyController.super.getFeature(type);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(manager(), plugin).filter(type::isInstance).map(type::cast).findFirst();
    }

    EssentialsPlugin essentials() {
        return plugin;
    }

    EconomyManager manager() {
        return plugin.getEconomyManager();
    }

    IStorage storage() {
        return plugin.getStorageManager().getStorage();
    }

    boolean isDatabase() {
        return plugin.getStorageManager().getType() != StorageType.JSON;
    }

    Lock lock(final UUID owner) {
        return locks.get(owner);
    }

    private Currency currency(final Economy economy) {
        return new ZEssentialsCurrency(this, economy.getName());
    }
}
