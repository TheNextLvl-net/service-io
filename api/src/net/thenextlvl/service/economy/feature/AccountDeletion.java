package net.thenextlvl.service.economy.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.UUID;

/**
 * Supported by economies in which accounts can be deleted.
 *
 * @since 3.0.0
 */
public interface AccountDeletion extends Feature {
    /**
     * Deletes the account of a player with all its money. Nothing else the plugin knows about the player is deleted.
     *
     * @param owner the unique id of the player
     * @return a lazy effect that produces {@code true} if the account was deleted, {@code false} if there was none, and
     * fails if the economy refused to delete it
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteAccount(UUID owner);
}
