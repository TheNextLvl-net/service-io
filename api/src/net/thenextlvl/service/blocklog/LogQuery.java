package net.thenextlvl.service.blocklog;

import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Describes what to look for in a block log.
 * <pre>{@code
 * LogQuery.around(location, 10, Duration.ofHours(2)).withPlayer(player).withActions(LogAction.DESTROY)
 * }</pre>
 *
 * @param center  the block to look at, or the center of the area. {@code null} for everywhere
 * @param radius  how many blocks the area reaches in each horizontal direction, or {@code 0} for only the block. An
 *                area covers the whole height of the world
 * @param age     how long ago it happened at most
 * @param player  who did it, or {@code null} for anyone and anything
 * @param actions what was done
 * @param limit   how many entries to look up at most. It does not apply to rollbacks
 * @since 3.0.0
 */
public record LogQuery(@Nullable Location center, int radius, Duration age, @Nullable OfflinePlayer player,
                       Set<LogAction> actions, int limit) {
    /**
     * The limit of queries that do not set one.
     *
     * @since 3.0.0
     */
    public static final int DEFAULT_LIMIT = 100;

    /**
     * Creates a query.
     *
     * @throws IllegalArgumentException if the query is for anyone and everywhere, there are no actions, the center has
     *                                  no world, or a number or the age is out of range
     * @since 3.0.0
     */
    public LogQuery {
        if (center == null && player == null) throw new IllegalArgumentException("A location or a player is required");
        if (center != null && center.getWorld() == null) throw new IllegalArgumentException("The center has no world");
        if (radius < 0) throw new IllegalArgumentException("The radius is negative: " + radius);
        if (!age.isPositive()) throw new IllegalArgumentException("The age is not positive: " + age);
        if (actions.isEmpty()) throw new IllegalArgumentException("There are no actions");
        if (limit < 1) throw new IllegalArgumentException("The limit is not positive: " + limit);
        center = center != null ? center.toBlockLocation() : null;
        actions = Set.copyOf(actions);
    }

    /**
     * Returns the center of the area.
     *
     * @return a copy of the center, or {@code null} for everywhere
     * @since 3.0.0
     */
    @Override
    public @Nullable Location center() {
        return center != null ? center.clone() : null;
    }

    /**
     * Looks for changes of one block.
     *
     * @param block the location of the block
     * @param age   how long ago it happened at most
     * @return the query
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static LogQuery at(final Location block, final Duration age) {
        return around(block, 0, age);
    }

    /**
     * Looks for changes in an area.
     *
     * @param center the center of the area
     * @param radius how many blocks the area reaches in each horizontal direction
     * @param age    how long ago it happened at most
     * @return the query
     * @since 3.0.0
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    public static LogQuery around(final Location center, final int radius, final Duration age) {
        return new LogQuery(center, radius, age, null, EnumSet.allOf(LogAction.class), DEFAULT_LIMIT);
    }

    /**
     * Looks for changes that a player made in any world.
     *
     * @param player the player
     * @param age    how long ago it happened at most
     * @return the query
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static LogQuery by(final OfflinePlayer player, final Duration age) {
        return new LogQuery(null, 0, age, player, EnumSet.allOf(LogAction.class), DEFAULT_LIMIT);
    }

    /**
     * Only looks for changes of a player.
     *
     * @param player the player
     * @return the new query
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public LogQuery withPlayer(final OfflinePlayer player) {
        return new LogQuery(center, radius, age, player, actions, limit);
    }

    /**
     * Only looks for some actions.
     *
     * @param actions the actions
     * @return the new query
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public LogQuery withActions(final LogAction... actions) {
        return new LogQuery(center, radius, age, player, Set.copyOf(List.of(actions)), limit);
    }

    /**
     * Changes how many entries to look up at most.
     *
     * @param limit the limit
     * @return the new query
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public LogQuery withLimit(final int limit) {
        return new LogQuery(center, radius, age, player, actions, limit);
    }
}
