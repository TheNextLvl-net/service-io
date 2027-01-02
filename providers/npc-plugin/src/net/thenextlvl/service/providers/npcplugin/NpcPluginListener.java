package net.thenextlvl.service.providers.npcplugin;

import de.eisi05.npc.api.enums.ClickActionType;
import de.eisi05.npc.api.events.NpcDamageEvent;
import de.eisi05.npc.api.events.NpcInteractEvent;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.character.event.EntityDamageCharacterEvent;
import net.thenextlvl.service.character.event.PlayerInteractCharacterEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class NpcPluginListener implements Listener {
    private final CharacterController controller;

    public NpcPluginListener(final CharacterController controller) {
        this.controller = controller;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(final NpcInteractEvent event) {
        final var player = event.getPlayer();
        if (player == null) return;
        final var type = ClickType.of(event.getAction() == ClickActionType.LEFT, player.isSneaking());
        final var interactEvent = new PlayerInteractCharacterEvent(
                controller, NpcPluginController.character(event.getNpc()), player, type
        );
        interactEvent.setCancelled(event.isCancelled());
        event.setCancelled(!interactEvent.callEvent());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(final NpcDamageEvent event) {
        final var damageEvent = new EntityDamageCharacterEvent(controller,
                NpcPluginController.character(event.getNpc()), event.getDamager(), DamageCause.ENTITY_ATTACK,
                event.getDamage(), event.isCritical());
        damageEvent.setCancelled(event.isCancelled());
        event.setCancelled(!damageEvent.callEvent());
        event.setDamage(damageEvent.getDamage());
    }
}
