package net.thenextlvl.service.providers.playerpoints;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.Leaderboard;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.models.SortedPlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The economy of PlayerPoints. Accounts can also belong to something else than a player.
 */
@DoNotWrap
@NullMarked
public final class PlayerPointsEconomyController implements EconomyController, Leaderboard {
    private static final int LOCKS = 64;

    private final List<Object> locks = IntStream.range(0, LOCKS).mapToObj(index -> new Object()).toList();
    private final PlayerPoints playerPoints;
    private final Currency currency;

    public PlayerPointsEconomyController(final Plugin plugin) {
        this.playerPoints = (PlayerPoints) plugin;
        this.currency = new PointsCurrency(playerPoints.getAPI());
    }

    @Override
    public Plugin getPlugin() {
        return playerPoints;
    }

    @Override
    public String getName() {
        return "PlayerPoints Economy";
    }

    @Override
    public Currency getDefaultCurrency() {
        return currency;
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new PlayerPointsAccount(this, playerPoints, owner, locks.get(Math.floorMod(owner.hashCode(), LOCKS)));
    }

    @Override
    public Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.async(() -> playerPoints.getAPI().getTopSortedPoints().stream()
                .map(player -> getAccount(player.getUniqueId()))
                .collect(Collectors.toUnmodifiableSet()));
    }

    /**
     * PlayerPoints leaves out accounts that do not belong to players after it applied the limit, unless it is
     * configured to rank them, so a page can have fewer entries than requested although there are more accounts.
     */
    @Override
    public Effect<@Unmodifiable List<RankedAccount>> getTopAccounts(final Currency currency, final int offset, final int limit) {
        if (offset < 0) throw new IllegalArgumentException("offset must not be negative: " + offset);
        if (limit < 0) throw new IllegalArgumentException("limit must not be negative: " + limit);
        return Effect.defer(() -> {
            if (limit == 0 || !getCurrencies().contains(currency)) return Effect.succeed(List.of());
            final var end = (int) Math.min((long) offset + limit, Integer.MAX_VALUE);
            return Effect.async(() -> playerPoints.getAPI().getTopSortedPoints(end).stream()
                    .sorted(Comparator.comparingInt(SortedPlayer::getPoints).reversed())
                    .skip(offset)
                    .map(player -> new RankedAccount(player.getUniqueId(), BigDecimal.valueOf(player.getPoints())))
                    .toList());
        });
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        if (type.isInstance(playerPoints)) return Optional.of(type.cast(playerPoints));
        final var api = playerPoints.getAPI();
        return type.isInstance(api) ? Optional.of(type.cast(api)) : Optional.empty();
    }
}
