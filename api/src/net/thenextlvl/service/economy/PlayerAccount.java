package net.thenextlvl.service.economy;

import org.jetbrains.annotations.Contract;

import java.util.UUID;

/**
 * The account of a player.
 *
 * @since 3.0.0
 */
public interface PlayerAccount extends Account {
    /**
     * Returns who the account belongs to. Some economies also have accounts for other things than players.
     *
     * @return the unique id of the owner
     * @since 3.0.0
     */
    @Contract(pure = true)
    UUID getOwner();
}
