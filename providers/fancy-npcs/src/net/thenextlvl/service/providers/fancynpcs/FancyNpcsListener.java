package net.thenextlvl.service.providers.fancynpcs;

import de.oliver.fancynpcs.api.actions.ActionTrigger;
import de.oliver.fancynpcs.api.events.NpcInteractEvent;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.character.event.PlayerInteractCharacterEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class FancyNpcsListener implements Listener {
    private final CharacterController controller;

    public FancyNpcsListener(final CharacterController controller) {
        this.controller = controller;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onNPCInteract(final NpcInteractEvent event) {
        final var type = ClickType.of(
                event.getInteractionType() != ActionTrigger.RIGHT_CLICK, event.getPlayer().isSneaking()
        );
        final var interactEvent = new PlayerInteractCharacterEvent(
                controller, new FancyCharacter(event.getNpc()),
                event.getPlayer(), type
        );
        interactEvent.setCancelled(event.isCancelled());
        event.setCancelled(!interactEvent.callEvent());
    }
}
