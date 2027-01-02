package net.thenextlvl.service.providers.hologramlib;

import com.maximde.hologramlib.event.HologramInteractEvent;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.hologram.action.HologramClick;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class HologramLibListener implements Listener {
    /**
     * Passes clicks on, which HologramLib reports on the thread that owns the player.
     */
    @EventHandler(ignoreCancelled = true)
    public void onHologramInteract(final HologramInteractEvent event) {
        event.getHologram().ifPresent(hologram -> HologramLibHologram.CLICKS.call(hologram.getId(), new HologramClick(
                new HologramLibHologram(hologram), event.getPlayer(),
                ClickType.of(event.isLeftClick(), event.getPlayer().isSneaking()), 0, null
        )));
    }
}
