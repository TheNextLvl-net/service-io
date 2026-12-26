package net.thenextlvl.service.providers.decentholograms;

import eu.decentsoftware.holograms.api.DecentHologramsAPI;
import eu.decentsoftware.holograms.api.holograms.Hologram;
import eu.decentsoftware.holograms.event.HologramClickEvent;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.action.ClickHandlers;
import net.thenextlvl.service.hologram.action.ClickType;
import net.thenextlvl.service.hologram.action.HologramClick;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.util.function.Consumer;

/**
 * Reports clicks on holograms.
 * <p>
 * DecentHolograms makes every hologram clickable while anyone listens to its event, which puts invisible entities in the
 * way of players. So the listener is only registered while there are handlers.
 */
@NullMarked
final class DecentClicks implements Listener {
    private static final ClickHandlers<String> HANDLERS = new ClickHandlers<>();
    private static final DecentClicks LISTENER = new DecentClicks();
    private static boolean registered;

    private DecentClicks() {
    }

    static boolean set(final Hologram hologram, final Plugin plugin, final Consumer<? super HologramClick> handler) {
        final var changed = HANDLERS.set(hologram.getName(), plugin, handler);
        updateListener();
        return changed;
    }

    static boolean remove(final Hologram hologram, final Plugin plugin) {
        final var changed = HANDLERS.remove(hologram.getName(), plugin);
        updateListener();
        return changed;
    }

    static void forget(final String hologram) {
        HANDLERS.remove(hologram);
        updateListener();
    }

    private static synchronized void updateListener() {
        final var needed = !HANDLERS.isEmpty();
        if (needed == registered) return;
        registered = needed;
        final var plugin = DecentHologramsAPI.get().getPlugin();
        if (needed) plugin.getServer().getPluginManager().registerEvents(LISTENER, plugin);
        else HandlerList.unregisterAll(LISTENER);
        Hologram.getCachedHolograms().forEach(hologram -> {
            hologram.hideClickableEntitiesAll();
            hologram.showClickableEntitiesAll();
        });
    }

    /**
     * Passes a click on, which DecentHolograms reports on the thread of the connection.
     */
    @EventHandler(ignoreCancelled = true)
    public void onClick(final HologramClickEvent event) {
        final var name = event.getHologram().getName();
        if (!HANDLERS.has(name)) {
            updateListener();
            return;
        }
        final var click = new HologramClick(new DecentHologram(event.getHologram()), event.getPlayer(),
                ClickType.valueOf(event.getClick().name()), event.getPage().getIndex(), null);
        Effect.on(PaperEffects.entity(event.getPlayer()), () -> {
            HANDLERS.call(name, click);
            return true;
        }).fork();
    }
}
