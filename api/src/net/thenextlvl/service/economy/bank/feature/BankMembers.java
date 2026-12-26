package net.thenextlvl.service.economy.bank.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Set;
import java.util.UUID;

/**
 * Supported by banks that several players share.
 *
 * @since 3.0.0
 */
public interface BankMembers extends Feature {
    /**
     * Returns the members of the bank, without its owner.
     *
     * @return a lazy effect that produces the unique ids of the members
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<UUID>> getMembers();

    /**
     * Makes a player a member of the bank.
     *
     * @param player the unique id of the player
     * @return a lazy effect that produces {@code true} if the player was added, {@code false} if they already were a
     * member or the owner, and fails if the provider refused to add them
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> addMember(UUID player);

    /**
     * Removes a member from the bank.
     *
     * @param player the unique id of the player
     * @return a lazy effect that produces {@code true} if the player was removed, {@code false} if they were not a
     * member, and fails if the provider refused to remove them
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> removeMember(UUID player);
}
