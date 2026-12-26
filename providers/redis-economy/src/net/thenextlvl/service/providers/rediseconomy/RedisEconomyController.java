package net.thenextlvl.service.providers.rediseconomy;

import dev.unnm3d.rediseconomy.api.RedisEconomyAPI;
import dev.unnm3d.rediseconomy.transaction.AccountID;
import dev.unnm3d.rediseconomy.transaction.Transaction;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.Leaderboard;
import net.thenextlvl.service.economy.feature.TransactionHistory;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@DoNotWrap
@NullMarked
public final class RedisEconomyController implements EconomyController, AccountCreation, Leaderboard, TransactionHistory {
    private static final int RECORDED_NAME_LENGTH = 8;

    private final Object[] locks = Stream.generate(Object::new).limit(64).toArray();
    private final Plugin plugin;

    public RedisEconomyController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "RedisEconomy";
    }

    @Override
    public Currency getDefaultCurrency() {
        return new RedisCurrency(api().getDefaultCurrency().getCurrencyName());
    }

    @Override
    public Set<Currency> getCurrencies() {
        return api().getCurrencies().stream()
                .map(currency -> new RedisCurrency(currency.getCurrencyName()))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Optional<Currency> getCurrency(final String name) {
        final var currency = new RedisCurrency(name);
        return currency.find().map(ignored -> currency);
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new RedisAccount(this, owner);
    }

    @Override
    public Effect<Set<PlayerAccount>> getAccounts() {
        return Effect.of(() -> api().getCurrencies().stream()
                .flatMap(currency -> currency.getAccounts().keySet().stream())
                .distinct()
                .map(this::getAccount)
                .collect(Collectors.toUnmodifiableSet()));
    }

    /**
     * {@inheritDoc}
     * <p>
     * Like on a player's first join, the account is created in every currency.
     */
    @Override
    public Effect<Boolean> createAccount(final OfflinePlayer player) {
        return Effect.async(() -> {
            final var name = player.getName();
            if (name == null)
                throw new IllegalArgumentException("The name of the player " + player.getUniqueId() + " is unknown");
            synchronized (lock(player.getUniqueId())) {
                var created = false;
                for (final var currency : List.copyOf(api().getCurrencies()))
                    created |= currency.createPlayerAccount(player.getUniqueId(), name);
                return created;
            }
        });
    }

    @Override
    public Effect<List<RankedAccount>> getTopAccounts(final Currency currency, final int offset, final int limit) {
        if (offset < 0) throw new IllegalArgumentException("The offset is negative: " + offset);
        if (limit < 0) throw new IllegalArgumentException("The limit is negative: " + limit);
        return Effect.async(() -> RedisCurrency.find(currency).map(redis -> redis.getAccounts().entrySet().stream()
                .map(account -> new RankedAccount(account.getKey(), BigDecimal.valueOf(account.getValue())))
                .sorted(Comparator.comparing(RankedAccount::balance).reversed())
                .skip(offset)
                .limit(limit)
                .toList()).orElseGet(List::of));
    }

    @Override
    public Effect<List<HistoryEntry>> getTransactions(final UUID owner, final int limit) {
        if (limit < 0) throw new IllegalArgumentException("The limit is negative: " + limit);
        return Effect.fromFuture(() -> api().getExchange().getTransactions(new AccountID(owner), Integer.MAX_VALUE))
                .map(transactions -> transactions.descendingMap().values().stream()
                        .flatMap(transaction -> entry(transaction).stream())
                        .limit(limit)
                        .toList());
    }

    /**
     * {@inheritDoc}
     * <p>
     * Whether transactions are recorded is configured per currency.
     */
    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == TransactionHistory.class && Optional.ofNullable(RedisEconomyAPI.getAPI()).stream()
                .flatMap(api -> api.getCurrencies().stream())
                .noneMatch(dev.unnm3d.rediseconomy.currency.Currency::shouldSaveTransactions)) return Optional.empty();
        return EconomyController.super.getFeature(type);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.ofNullable(RedisEconomyAPI.getAPI()).filter(type::isInstance).map(type::cast);
    }

    RedisEconomyAPI api() {
        final var api = RedisEconomyAPI.getAPI();
        if (api == null) throw new IllegalStateException("RedisEconomy is not enabled");
        return api;
    }

    Object lock(final UUID owner) {
        return locks[Math.floorMod(owner.hashCode(), locks.length)];
    }

    /**
     * Returns the name RedisEconomy knows a player by. It sends the name along with every balance.
     */
    @Nullable String findName(final UUID owner) {
        final var player = plugin.getServer().getPlayer(owner);
        return player != null ? player.getName() : api().getUsernameFromUUIDCache(owner);
    }

    private Optional<HistoryEntry> entry(final Transaction transaction) {
        return findRecorded(transaction.getCurrencyName()).map(currency -> new HistoryEntry(
                Instant.ofEpochMilli(transaction.getTimestamp()), currency, BigDecimal.valueOf(transaction.getAmount()),
                Optional.of(transaction.getActor()).filter(actor -> actor.isPlayer() && !actor.isServer()).map(AccountID::getUUID),
                Optional.ofNullable(transaction.getReason()).filter(reason -> !reason.isBlank())));
    }

    /**
     * Finds the currency of a recorded transaction. Only the first 8 bytes of its name are recorded, so there is none
     * if several currencies start with them.
     */
    private Optional<Currency> findRecorded(final String recorded) {
        final var matches = getCurrencies().stream()
                .filter(currency -> truncate(currency.getName()).equals(recorded))
                .toList();
        return matches.size() == 1 ? Optional.of(matches.getFirst()) : Optional.empty();
    }

    private static String truncate(final String name) {
        final var bytes = name.getBytes(StandardCharsets.ISO_8859_1);
        return new String(Arrays.copyOf(bytes, Math.min(bytes.length, RECORDED_NAME_LENGTH)), StandardCharsets.ISO_8859_1);
    }
}
