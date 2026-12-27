package net.thenextlvl.service.blocklog.feature;

import net.thenextlvl.service.Feature;
import net.thenextlvl.service.blocklog.Actor;
import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;

/**
 * Block logs that other plugins can add their own changes of containers to.
 * <p>
 * The change itself is made by the caller. The methods return immediately, the plugin writes the entry later. Call them
 * on the thread that owns the container.
 *
 * @see Recording
 * @since 3.0.0
 */
public interface ContainerRecording extends Feature {
    /**
     * Logs that an item was put into a container.
     *
     * @param actor     who did it
     * @param container the location of the container
     * @param item      the item, with the amount that was moved
     * @return {@code true} if the plugin accepted the entry
     * @since 3.0.0
     */
    boolean logDeposit(Actor actor, Location container, ItemStack item);

    /**
     * Logs that an item was taken out of a container.
     *
     * @param actor     who did it
     * @param container the location of the container
     * @param item      the item, with the amount that was moved
     * @return {@code true} if the plugin accepted the entry
     * @since 3.0.0
     */
    boolean logWithdraw(Actor actor, Location container, ItemStack item);
}
