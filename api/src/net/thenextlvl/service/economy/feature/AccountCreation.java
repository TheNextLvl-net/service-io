package net.thenextlvl.service.economy.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.UUID;

/**
 * Supported by economies in which accounts can be created. The others create accounts on their own, for example when a
 * player joins.
 *
 * @since 3.0.0
 */
public interface AccountCreation extends Feature {
    /**
     * Creates an account.
     *
     * @param owner the id of the owner, usually a player
     * @param name  the name of the owner, which several economies store, show and look accounts up by
     * @return a lazy effect that produces {@code true} if the account was created, {@code false} if it already existed,
     * and fails with an {@link IllegalStateException} if the economy refused to create it
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> createAccount(UUID owner, String name);

    /**
     * Creates the account of a player under their name. This fails with an {@link IllegalStateException} if the server
     * does not know the name, because the player never joined.
     *
     * @param player the player
     * @return a lazy effect like the one of {@link #createAccount(UUID, String)}
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> createAccount(final OfflinePlayer player) {
        return Effect.defer(() -> {
            final var name = player.getName();
            return name != null ? createAccount(player.getUniqueId(), name) : Effect.fail(new IllegalStateException(
                    "No account was created for " + player.getUniqueId() + ", because the server does not know their name"));
        });
    }
}
