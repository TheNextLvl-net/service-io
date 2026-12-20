package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.Availability;
import net.thenextlvl.diagnostics.Requirement;
import net.thenextlvl.effect.Effect;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.Collection;
import java.util.Comparator;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.function.Supplier;

/**
 * Supplies the online player that player-dependent scenarios run against: the player who asked for the run with
 * {@code /service test} while that run lasts, and otherwise any online player.
 */
public final class Players {
    private final ConcurrentLinkedDeque<UUID> preferred = new ConcurrentLinkedDeque<>();
    private final Supplier<? extends Collection<? extends Player>> online;
    private final Requirement<Player> requirement;

    /**
     * Creates the supplier.
     *
     * @param online looks up the online players, for example {@code server::getOnlinePlayers}
     */
    public Players(final Supplier<? extends Collection<? extends Player>> online) {
        this.online = Objects.requireNonNull(online, "online");
        this.requirement = Requirement.of("online player", find());
    }

    /**
     * Returns the requirement that provides the player. Share it between scenarios, since requirements compare by
     * identity.
     *
     * @return the requirement
     */
    @Contract(pure = true)
    public Requirement<Player> requirement() {
        return requirement;
    }

    /**
     * Returns an effect that looks for the player.
     *
     * @return an effect producing the player, or the reason there is none
     */
    @CheckReturnValue
    @Contract(value = "-> new", pure = true)
    public Effect<Availability<Player>> find() {
        return Effect.of(() -> {
            final var players = online.get();
            for (final var uuid : preferred) {
                for (final var player : players) {
                    if (player.getUniqueId().equals(uuid)) return Availability.available(player);
                }
            }
            return players.stream()
                    .min(Comparator.comparing(Player::getName))
                    .<Availability<Player>>map(Availability::available)
                    .orElseGet(() -> Availability.unavailable("no player is online"));
        });
    }

    /**
     * Prefers a player until the returned action is run, for example while a run that they started lasts.
     *
     * @param player the player's unique id
     * @return removes the preference again
     */
    public Runnable prefer(final UUID player) {
        Objects.requireNonNull(player, "player");
        preferred.addFirst(player);
        return () -> preferred.removeFirstOccurrence(player);
    }
}
