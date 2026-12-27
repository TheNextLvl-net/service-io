package net.thenextlvl.service.providers.playernames;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.jspecify.annotations.NullMarked;

import java.util.UUID;

/**
 * Finds the names of players for plugins that store names instead of IDs.
 */
@NullMarked
public final class PlayerNames {
    private PlayerNames() {
    }

    /**
     * Returns the name of a player.
     *
     * @param player the player
     * @return the name
     * @throws IllegalArgumentException if the server does not know the name
     */
    public static String of(final OfflinePlayer player) {
        final var name = player.getName();
        return name != null ? name : of(player.getUniqueId());
    }

    /**
     * Returns the name of a player.
     *
     * @param uniqueId the ID of the player
     * @return the name
     * @throws IllegalArgumentException if the server does not know the name
     */
    public static String of(final UUID uniqueId) {
        final var profile = Bukkit.createProfile(uniqueId);
        profile.completeFromCache();
        final var name = profile.getName() != null ? profile.getName() : Bukkit.getOfflinePlayer(uniqueId).getName();
        if (name == null)
            throw new IllegalArgumentException("The server does not know the name of the player " + uniqueId);
        return name;
    }
}
