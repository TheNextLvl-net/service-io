package net.thenextlvl.service.hologram.action;

import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Contract;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Keeps the click handlers of holograms, for plugins that implement
 * {@link net.thenextlvl.service.hologram.feature.Clickable}. Handlers of disabled plugins are not called and dropped.
 *
 * @param <K> what identifies a hologram, such as its name
 * @since 3.0.0
 */
public final class ClickHandlers<K> {
    private final Map<K, Map<Plugin, Consumer<? super HologramClick>>> handlers = new ConcurrentHashMap<>();

    /**
     * Sets the handler of a plugin.
     *
     * @param hologram the hologram
     * @param plugin   the plugin
     * @param handler  the handler
     * @return whether something changed
     * @since 3.0.0
     */
    public boolean set(final K hologram, final Plugin plugin, final Consumer<? super HologramClick> handler) {
        final var changed = new boolean[1];
        handlers.compute(hologram, (ignored, current) -> {
            final var updated = current != null
                    ? current
                    : new ConcurrentHashMap<Plugin, Consumer<? super HologramClick>>();
            changed[0] = updated.put(plugin, handler) != handler;
            return updated;
        });
        return changed[0];
    }

    /**
     * Removes the handler of a plugin.
     *
     * @param hologram the hologram
     * @param plugin   the plugin
     * @return whether the plugin had one
     * @since 3.0.0
     */
    public boolean remove(final K hologram, final Plugin plugin) {
        final var changed = new boolean[1];
        handlers.computeIfPresent(hologram, (ignored, current) -> {
            changed[0] = current.remove(plugin) != null;
            return current.isEmpty() ? null : current;
        });
        return changed[0];
    }

    /**
     * Removes all handlers of a hologram, which was deleted.
     *
     * @param hologram the hologram
     * @since 3.0.0
     */
    public void remove(final K hologram) {
        handlers.remove(hologram);
    }

    /**
     * Checks whether a hologram has a handler of an enabled plugin.
     *
     * @param hologram the hologram
     * @return whether clicks have to be reported
     * @since 3.0.0
     */
    public boolean has(final K hologram) {
        dropDisabled(hologram);
        return handlers.containsKey(hologram);
    }

    /**
     * Checks whether no hologram has a handler of an enabled plugin.
     *
     * @return whether no clicks have to be reported
     * @since 3.0.0
     */
    public boolean isEmpty() {
        handlers.keySet().forEach(this::dropDisabled);
        return handlers.isEmpty();
    }

    /**
     * Calls the handlers of a hologram. One that fails is logged and does not keep the others from being called.
     *
     * @param hologram the hologram
     * @param click    the click
     * @since 3.0.0
     */
    public void call(final K hologram, final HologramClick click) {
        if (!has(hologram)) return;
        Optional.ofNullable(handlers.get(hologram)).ifPresent(current -> current.forEach((plugin, handler) -> {
            try {
                handler.accept(click);
            } catch (final Exception e) {
                plugin.getLogger()
                        .log(Level.SEVERE, "Failed to handle a click on the hologram " + click.hologram().getName(), e);
            }
        }));
    }

    @Contract(mutates = "this")
    private void dropDisabled(final K hologram) {
        handlers.computeIfPresent(hologram, (ignored, current) -> {
            current.keySet().removeIf(plugin -> !plugin.isEnabled());
            return current.isEmpty() ? null : current;
        });
    }
}
