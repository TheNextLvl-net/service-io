package net.thenextlvl.service.blocklog;

import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

/**
 * Who changed something. This can be a player or something else, such as a creeper, fire or a plugin.
 *
 * @param name     the name of the player, or what else it was, as the plugin calls it
 * @param uniqueId the ID of the player, or {@code null} if it was not a player or the plugin does not know the ID
 * @since 3.0.0
 */
public record Actor(String name, @Nullable UUID uniqueId) {
    /**
     * Returns the actor for a player.
     *
     * @param player the player
     * @return the actor
     * @throws IllegalArgumentException if the player never joined and has no name
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public static Actor of(final OfflinePlayer player) {
        final var name = player.getName();
        if (name == null) throw new IllegalArgumentException(player.getUniqueId() + " never joined");
        return new Actor(name, player.getUniqueId());
    }

    /**
     * Returns the actor for a plugin that changes something on its own.
     *
     * @param plugin the plugin
     * @return the actor
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public static Actor of(final Plugin plugin) {
        return new Actor(plugin.getName(), null);
    }
}
