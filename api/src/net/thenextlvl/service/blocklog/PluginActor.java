package net.thenextlvl.service.blocklog;

import org.bukkit.plugin.Plugin;

/**
 * A plugin that changed something on its own.
 *
 * @param plugin the plugin
 * @since 3.0.0
 */
public record PluginActor(Plugin plugin) implements Actor {
}
