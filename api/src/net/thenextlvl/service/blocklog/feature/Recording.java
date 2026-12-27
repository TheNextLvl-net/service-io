package net.thenextlvl.service.blocklog.feature;

import net.thenextlvl.service.Feature;
import net.thenextlvl.service.blocklog.Actor;
import org.bukkit.block.BlockState;

/**
 * Block logs that other plugins can add their own changes of blocks to.
 * <pre>{@code
 * final var destroyed = block.getState();
 * block.setType(Material.AIR);
 * log.require(Recording.class).logDestroy(Actor.of(player), destroyed);
 * }</pre>
 * The change itself is made by the caller. The methods return immediately, the plugin writes the entry later. Call them
 * on the thread that owns the block.
 *
 * @see ContainerRecording
 * @since 3.0.0
 */
public interface Recording extends Feature {
    /**
     * Logs that a block was placed.
     *
     * @param actor    who placed it
     * @param placed   the block that was placed
     * @param replaced what was there before
     * @return {@code true} if the plugin accepted the entry
     * @since 3.0.0
     */
    boolean logPlace(Actor actor, BlockState placed, BlockState replaced);

    /**
     * Logs that a block was destroyed.
     *
     * @param actor     who destroyed it
     * @param destroyed the block before it was destroyed
     * @return {@code true} if the plugin accepted the entry
     * @since 3.0.0
     */
    boolean logDestroy(Actor actor, BlockState destroyed);
}
