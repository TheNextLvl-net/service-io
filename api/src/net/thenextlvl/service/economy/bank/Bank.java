package net.thenextlvl.service.economy.bank;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.bank.feature.BankMembers;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.Optional;
import java.util.UUID;

/**
 * An account that is separate from what players carry with them. A player can own any number of banks.
 * <p>
 * Banks that several players share support the feature {@link BankMembers}.
 *
 * @implSpec Extend {@link net.thenextlvl.service.economy.AbstractAccount}.
 * @since 1.0.0
 */
public interface Bank extends Account {
    /**
     * Returns the text that identifies the bank within its provider. It never changes, but it is not meant to be shown
     * to players.
     *
     * @return the unique id of the bank
     * @since 3.0.0
     */
    @Contract(pure = true)
    String getId();

    /**
     * Returns the name of the bank. Several banks can have the same name.
     *
     * @return the name to show to players
     * @since 1.0.0
     */
    @Contract(pure = true)
    String getName();

    /**
     * Returns who owns the bank.
     *
     * @return the unique id of the owner, or empty if the bank has no owner or the provider does not tell
     * @since 3.0.0
     */
    @Contract(pure = true)
    Optional<UUID> getOwner();

    /**
     * Checks whether a player is allowed to do something with this bank. Transactions do not check this, because
     * plugins may also act on their own behalf.
     *
     * @param player the unique id of the player
     * @param action what the player wants to do
     * @return a lazy effect that produces {@code true} if the player is allowed to do it
     * @implSpec The default implementation allows everything to the owner and to members. Override it if the provider
     * has permissions of its own.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> isAllowed(final UUID player, final BankAction action) {
        return Effect.defer(() -> {
            if (getOwner().filter(player::equals).isPresent()) return Effect.succeed(true);
            return getFeature(BankMembers.class)
                    .map(members -> members.getMembers().map(all -> all.contains(player)))
                    .orElseGet(() -> Effect.succeed(false));
        });
    }
}
