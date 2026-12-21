package net.thenextlvl.service.plugin.wrapper.service;

import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Describes why a wrapped economy did not create an account.
 */
@NullMarked
final class Accounts {
    private Accounts() {
    }

    /**
     * Creates the failure for an account the economy did not create.
     *
     * @param player the owner of the account
     * @param world  the world of the account, or {@code null} for a global account
     * @param exists whether the economy has an account for the player after refusing to create one
     * @return the failure to report
     */
    static IllegalStateException notCreated(final OfflinePlayer player, @Nullable final World world, final boolean exists) {
        final var where = world != null ? " in world " + world.key() : "";
        return new IllegalStateException(exists
                ? "Account for " + player.getUniqueId() + where + " already exists"
                : "The economy refused to create an account for " + player.getUniqueId() + where);
    }
}
