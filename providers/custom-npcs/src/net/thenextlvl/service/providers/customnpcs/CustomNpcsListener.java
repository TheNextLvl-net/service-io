package net.thenextlvl.service.providers.customnpcs;

import dev.foxikle.customnpcs.api.events.NpcInteractEvent;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.character.event.PlayerInteractCharacterEvent;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.RegisteredListener;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class CustomNpcsListener implements Listener {
    private final CharacterController controller;

    private CustomNpcsListener(final CharacterController controller) {
        this.controller = controller;
    }

    /**
     * Listens to clicks. The server cannot find the listeners of the event, because CustomNPCs only gives them to an event
     * that exists, so this asks one that is never called.
     */
    @SuppressWarnings("DataFlowIssue")
    public static void register(final CharacterController controller) {
        final var listener = new CustomNpcsListener(controller);
        new NpcInteractEvent(null, null).getHandlers().register(new RegisteredListener(listener,
                (ignored, event) -> listener.onEvent(event), EventPriority.LOWEST, controller.getPlugin(), false));
    }

    /**
     * Passes clicks on. CustomNPCs only has right clicks, and all of its events share their listeners.
     */
    private void onEvent(final Event event) {
        if (!(event instanceof final NpcInteractEvent click)) return;
        final var player = click.getPlayer();
        controller.getCharacter(click.getNpc().getUniqueID().toString()).ifPresent(character -> {
            final var interactEvent = new PlayerInteractCharacterEvent(controller, character, player,
                    ClickType.of(false, player.isSneaking()));
            interactEvent.setCancelled(click.isCancelled());
            click.setCancelled(!interactEvent.callEvent());
        });
    }
}
