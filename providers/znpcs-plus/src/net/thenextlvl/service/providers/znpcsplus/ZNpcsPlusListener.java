package net.thenextlvl.service.providers.znpcsplus;

import lol.pyr.znpcsplus.api.event.NpcInteractEvent;
import lol.pyr.znpcsplus.api.interaction.InteractionType;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.character.event.PlayerInteractCharacterEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class ZNpcsPlusListener implements Listener {
    private final CharacterController controller;

    public ZNpcsPlusListener(final CharacterController controller) {
        this.controller = controller;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(final NpcInteractEvent event) {
        final var type = ClickType.of(
                event.getClickType() == InteractionType.LEFT_CLICK, event.getPlayer().isSneaking()
        );
        final var interactEvent = new PlayerInteractCharacterEvent(
                controller, new ZNpcCharacter(event.getEntry()), event.getPlayer(), type
        );
        interactEvent.setCancelled(event.isCancelled());
        event.setCancelled(!interactEvent.callEvent());
    }
}
