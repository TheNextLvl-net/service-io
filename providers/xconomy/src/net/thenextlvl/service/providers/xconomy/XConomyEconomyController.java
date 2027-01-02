package net.thenextlvl.service.providers.xconomy;

import dev.nonswag.effect.Effect;
import dev.nonswag.effect.KeyedLock;
import me.yic.xconomy.XConomyLoad;
import me.yic.xconomy.api.XConomyAPI;
import me.yic.xconomy.data.DataCon;
import me.yic.xconomy.data.DataLink;
import me.yic.xconomy.data.caches.Cache;
import me.yic.xconomy.data.tracking.TransactionQuery;
import me.yic.xconomy.data.tracking.TransactionRecord;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.AccountDeletion;
import net.thenextlvl.service.economy.feature.Leaderboard;
import net.thenextlvl.service.economy.feature.TransactionHistory;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntFunction;
import java.util.stream.Stream;

/**
 * The economy of XConomy, which queries its database for players that are not in its cache.
 */
@DoNotWrap
@NullMarked
public final class XConomyEconomyController
        implements EconomyController, AccountCreation, AccountDeletion, Leaderboard, TransactionHistory {
    private static final int MAX_RECORDS = 1 << 30;

    private final KeyedLock<UUID> locks = new KeyedLock<>();
    private final Currency currency = new XConomyCurrency();
    private final Plugin plugin;

    public XConomyEconomyController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "XConomy";
    }

    @Override
    public Currency getDefaultCurrency() {
        return currency;
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new XConomyAccount(this, owner);
    }

    /**
     * {@inheritDoc}
     * <p>
     * XConomy answers that it created an account even if it did not, for example because another player has the same
     * name, so this looks it up in the database afterwards.
     */
    @Override
    public Effect<Boolean> createAccount(final OfflinePlayer player) {
        final var owner = player.getUniqueId();
        return locks.run(owner, Effect.async(() -> {
            if (DataCon.getPlayerData(owner) != null) return false;
            final var name = player.getName();
            if (name == null) throw new IllegalStateException("XConomy needs the name of the player " + owner);
            DataLink.newPlayer(owner, name);
            DataCon.deletedatafromcache(owner);
            if (DataCon.getPlayerData(owner) == null)
                throw new IllegalStateException("XConomy refused to create an account for " + name);
            return true;
        }));
    }

    /**
     * {@inheritDoc}
     * <p>
     * XConomy kicks the player if they are online, because it only creates accounts when players join.
     */
    @Override
    public Effect<Boolean> deleteAccount(final UUID owner) {
        return locks.run(owner, Effect.async(() -> {
            final var data = DataCon.getPlayerData(owner);
            if (data == null) return false;
            DataCon.deletePlayerData(data);
            if (DataCon.getPlayerData(owner) != null)
                throw new IllegalStateException("XConomy could not delete the account of " + owner);
            return true;
        }));
    }

    /**
     * {@inheritDoc}
     * <p>
     * XConomy only ranks as many accounts as configured, 10 by default, and leaves out those an admin has hidden. It
     * keeps the names of the players, whose current balances are looked up here.
     */
    @Override
    public Effect<List<RankedAccount>> getTopAccounts(final Currency currency, final int offset, final int limit) {
        if (offset < 0) throw new IllegalArgumentException("The offset is negative: " + offset);
        if (limit < 0) throw new IllegalArgumentException("The limit is negative: " + limit);
        if (!this.currency.equals(currency)) return Effect.succeed(List.of());
        return Effect.async(() -> new ArrayList<@Nullable String>(Cache.baltop_papi).stream()
                .filter(Objects::nonNull)
                .map(DataCon::getPlayerData)
                .filter(Objects::nonNull)
                .map(data -> new RankedAccount(data.getUniqueId(), XConomyAccount.balance(data, currency)))
                .sorted(Comparator.comparing(RankedAccount::balance).reversed())
                .skip(offset)
                .limit(limit)
                .toList());
    }

    /**
     * {@inheritDoc}
     * <p>
     * Leaves out when a balance was replaced, because XConomy only records the new balance and not the change.
     */
    @Override
    public Effect<List<HistoryEntry>> getTransactions(final UUID owner, final int limit) {
        if (limit < 0) throw new IllegalArgumentException("The limit is negative: " + limit);
        if (limit == 0) return Effect.succeed(List.of());
        return Effect.async(() -> {
            final var data = DataCon.getPlayerData(owner);
            if (data == null) return List.of();
            final var id = data.getUniqueId();
            return Stream.concat(
                            find(id, "DEPOSIT", limit, size -> TransactionQuery.getIncomeTransactions(id, 1, size)),
                            find(id, "WITHDRAW", limit, size -> TransactionQuery.getExpenseTransactions(id, 1, size))
                    )
                    .sorted(Comparator.comparing(TransactionRecord::getDatetime)
                            .thenComparing(TransactionRecord::getId)
                            .reversed())
                    .limit(limit)
                    .map(this::entry)
                    .toList();
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * XConomy only records transactions in MySQL, MariaDB and PostgreSQL, and only if it is configured to track them.
     */
    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == TransactionHistory.class && !XConomyLoad.isTransactionTrackingEnabled()) return Optional.empty();
        return EconomyController.super.getFeature(type);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type == XConomyAPI.class ? Optional.of(type.cast(new XConomyAPI())) : Optional.empty();
    }

    /**
     * Queries more and more records until enough of them belong to the player. XConomy also returns the other side of
     * each transfer, and replaced balances.
     */
    private static Stream<TransactionRecord> find(
            final UUID owner, final String operation, final int limit,
            final IntFunction<List<TransactionRecord>> query
    ) {
        var size = (int) Math.min(limit * 2L + 1, MAX_RECORDS);
        while (true) {
            final var records = query.apply(size);
            final var matches = records.stream()
                    .filter(record -> owner.equals(record.getUid()) && operation.equals(record.getOperation()))
                    .toList();
            if (matches.size() >= limit || records.size() < size || size == MAX_RECORDS) return matches.stream();
            size = (int) Math.min(size * 2L, MAX_RECORDS);
        }
    }

    private HistoryEntry entry(final TransactionRecord record) {
        final var deposit = record.getOperation().equals("DEPOSIT");
        final BigDecimal amount = currency.round(record.getAmount());
        return new HistoryEntry(
                record.getDatetime().toInstant(), currency, deposit ? amount : amount.negate(),
                Optional.ofNullable(deposit ? record.getFromUid() : record.getToUid())
                        .filter(other -> !other.equals(record.getUid())),
                Optional.ofNullable(record.getTransactionType())
        );
    }
}
