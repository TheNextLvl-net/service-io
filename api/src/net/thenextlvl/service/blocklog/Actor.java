package net.thenextlvl.service.blocklog;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Contract;

/**
 * Who changed something.
 * <pre>{@code
 * switch (entry.actor()) {
 *     case PlayerActor(var uniqueId) -> ...
 *     case EntityActor(var uniqueId, var type) -> ...
 *     case PluginActor(var plugin) -> ...
 *     case NamedActor(var name) -> ...
 * }
 * }</pre>
 *
 * @since 3.0.0
 */
public sealed interface Actor permits PlayerActor, EntityActor, PluginActor, NamedActor {
    /**
     * Returns the actor for a player.
     *
     * @param player the player
     * @return the actor
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static PlayerActor of(final OfflinePlayer player) {
        return new PlayerActor(player.getUniqueId());
    }

    /**
     * Returns the actor for a player who is online.
     *
     * @param player the player
     * @return the actor
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static PlayerActor of(final Player player) {
        return new PlayerActor(player.getUniqueId());
    }

    /**
     * Returns the actor for an entity.
     *
     * @param entity the entity
     * @return the actor, which is a {@link PlayerActor} for players
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static Actor of(final Entity entity) {
        return entity instanceof final Player player
                ? of(player)
                : new EntityActor(entity.getUniqueId(), entity.getType());
    }

    /**
     * Returns the actor for a plugin that changes something on its own.
     *
     * @param plugin the plugin
     * @return the actor
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static PluginActor of(final Plugin plugin) {
        return new PluginActor(plugin);
    }

    /**
     * Returns the actor for something that is not a player and that a block log only knows by its name.
     *
     * @param name the name
     * @return a {@link PluginActor} if a plugin with this name is installed, or else a {@link NamedActor}
     * @since 3.0.0
     */
    @Contract("_ -> new")
    static Actor named(final String name) {
        final var plugin = Bukkit.getPluginManager().getPlugin(name);
        return plugin != null ? new PluginActor(plugin) : new NamedActor(name);
    }
}
