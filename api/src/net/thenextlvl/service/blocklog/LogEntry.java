package net.thenextlvl.service.blocklog;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.Contract;

import java.time.Instant;

/**
 * Something that was logged.
 *
 * @since 3.0.0
 */
public sealed interface LogEntry {
    /**
     * Returns when it happened.
     *
     * @return the time
     * @since 3.0.0
     */
    @Contract(pure = true)
    Instant time();

    /**
     * Returns who did it.
     *
     * @return the actor
     * @since 3.0.0
     */
    @Contract(pure = true)
    Actor actor();

    /**
     * Returns what was done.
     *
     * @return the action
     * @since 3.0.0
     */
    @Contract(pure = true)
    LogAction action();

    /**
     * Returns the location of the block or the container.
     *
     * @return the location
     * @since 3.0.0
     */
    @Contract(pure = true)
    Location location();

    /**
     * Returns whether this was undone by a rollback.
     *
     * @return {@code true} if it was undone
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean rolledBack();

    /**
     * A block that was placed or destroyed.
     *
     * @param time       when it happened
     * @param actor      who did it
     * @param action     {@link LogAction#PLACE} or {@link LogAction#DESTROY}
     * @param location   the location of the block
     * @param rolledBack whether this was undone by a rollback
     * @param block      the block that was placed or destroyed
     * @since 3.0.0
     */
    record Block(
            Instant time, Actor actor, LogAction action, Location location, boolean rolledBack,
            BlockData block
    ) implements LogEntry {
    }

    /**
     * An item that was put into a container or taken out of it.
     *
     * @param time       when it happened
     * @param actor      who did it
     * @param action     {@link LogAction#DEPOSIT} or {@link LogAction#WITHDRAW}
     * @param location   the location of the container
     * @param rolledBack whether this was undone by a rollback
     * @param item       the type of the item
     * @param amount     how many items were moved
     * @since 3.0.0
     */
    record Item(
            Instant time, Actor actor, LogAction action, Location location, boolean rolledBack,
            Material item, int amount
    ) implements LogEntry {
    }
}
