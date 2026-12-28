package net.thenextlvl.service.hologram.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.hologram.action.HologramClick;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.function.Consumer;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} that report clicks to other plugins.
 * <pre>{@code
 * hologram.getFeature(Clickable.class).ifPresent(clickable -> clickable.onClick(plugin, click ->
 *         click.player().sendMessage(Component.text("Hello!"))).fork());
 * }</pre>
 * Handlers are not saved. For something that has to work after a restart without a plugin, use {@link ClickActions}.
 *
 * @since 3.0.0
 */
public interface Clickable extends Feature {
    /**
     * Calls a handler each time a player clicks the hologram, on the thread that owns the player. A plugin has one
     * handler for each hologram, so this replaces the previous one. It is removed when the plugin is disabled.
     *
     * @param plugin  the plugin that handles the clicks
     * @param handler the handler
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> onClick(Plugin plugin, Consumer<? super HologramClick> handler);

    /**
     * Removes the handler of a plugin.
     *
     * @param plugin the plugin
     * @return a lazy effect that produces whether the plugin had a handler
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> removeClickHandler(Plugin plugin);
}
