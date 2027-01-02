package net.thenextlvl.service.providers.essentials;

import com.earth2me.essentials.api.Economy;
import dev.nonswag.effect.Effect;
import net.ess3.api.IEssentials;
import net.essentialsx.api.v2.services.BalanceTop;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.Leaderboard;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * The economy of EssentialsX. Accounts can also belong to NPCs, such as the towns of other plugins.
 */
@DoNotWrap
@NullMarked
public final class EssentialsEconomyController implements EconomyController, Leaderboard {
    private static final Duration RANKING_LIFETIME = Duration.ofMinutes(2);

    private final IEssentials essentials;
    private final Currency currency;

    /**
     * Creates the controller. It formats an amount right away, because Essentials caches the message for that in a map
     * that fails if two threads fill it at the same time.
     *
     * @param plugin the Essentials plugin
     */
    public EssentialsEconomyController(final Plugin plugin) {
        this.essentials = (IEssentials) plugin;
        this.currency = new EssentialsCurrency(essentials);
        Economy.format(BigDecimal.ZERO);
    }

    /**
     * Checks whether the economy of Essentials is turned on in its configuration.
     *
     * @param plugin the Essentials plugin
     * @return {@code false} if Essentials is used without its economy
     */
    public static boolean isEnabled(final Plugin plugin) {
        return !((IEssentials) plugin).getSettings().isEcoDisabled();
    }

    @Override
    public Plugin getPlugin() {
        return essentials;
    }

    @Override
    public String getName() {
        return "Essentials";
    }

    @Override
    public Currency getDefaultCurrency() {
        return currency;
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new EssentialsAccount(this, essentials, owner);
    }

    @Override
    public Effect<@Unmodifiable Set<PlayerAccount>> getAccounts() {
        return Effect.of(() -> essentials.getUsers().getAllUserUUIDs().stream()
                .map(this::getAccount)
                .collect(Collectors.toUnmodifiableSet()));
    }

    /**
     * Returns the ranking of {@code /baltop}, which leaves out exempt players and ends at the configured limit. Like
     * the command, it calculates the ranking again if it is older than two minutes.
     */
    @Override
    public Effect<@Unmodifiable List<RankedAccount>> getTopAccounts(
            final Currency currency, final int offset, final int limit
    ) {
        if (offset < 0) throw new IllegalArgumentException("offset must not be negative: " + offset);
        if (limit < 0) throw new IllegalArgumentException("limit must not be negative: " + limit);
        return Effect.defer(() -> {
            if (!getCurrencies().contains(currency)) return Effect.succeed(List.of());
            return Effect.sync(() -> refresh(essentials.getBalanceTop()))
                    .flatMap(refreshed -> Effect.fromFuture(() -> refreshed))
                    .map(ignored -> essentials.getBalanceTop().getBalanceTopCache().values().stream()
                            .skip(offset)
                            .limit(limit)
                            .map(entry -> new RankedAccount(entry.getUuid(), entry.getBalance()))
                            .toList());
        });
    }

    /**
     * Must be called on the server thread, because Essentials loses track of calculations that are started at the same
     * time. It returns no future if the calculation ended before the method did.
     */
    private static CompletableFuture<Void> refresh(final BalanceTop ranking) {
        final var age = System.currentTimeMillis() - ranking.getCacheAge();
        if (age < RANKING_LIFETIME.toMillis()) return CompletableFuture.completedFuture(null);
        final var calculation = ranking.calculateBalanceTopMapAsync();
        return calculation != null ? calculation : CompletableFuture.completedFuture(null);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(essentials) ? Optional.of(type.cast(essentials)) : Optional.empty();
    }
}
