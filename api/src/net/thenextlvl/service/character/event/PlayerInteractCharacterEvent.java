package net.thenextlvl.service.character.event;

import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterController;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;

/**
 * Called when a player clicks a character. Every plugin reports clicks, but some do so on another thread, which
 * {@link #isAsynchronous()} tells.
 * <pre>{@code
 * @EventHandler
 * public void onClick(PlayerInteractCharacterEvent event) {
 *     if (event.getCharacter().getId().equals(shop) && event.getType().isRight()) openShop(event.getPlayer());
 * }
 * }</pre>
 * Cancelling the event keeps the character from doing what it does itself when it is clicked.
 *
 * @since 2.2.0
 */
public class PlayerInteractCharacterEvent extends CharacterEvent implements Cancellable {
    private final Player player;
    private final ClickType type;
    private boolean cancelled;

    /**
     * Constructs an event representing a player's interaction with a character.
     *
     * @param controller the character controller managing the character involved in the event
     * @param character  the character being interacted with
     * @param player     the player performing the interaction
     * @param type       how the player clicked
     * @since 3.0.0
     */
    public PlayerInteractCharacterEvent(final CharacterController controller, final Character character,
                                        final Player player, final ClickType type) {
        super(controller, character);
        this.player = player;
        this.type = type;
    }

    /**
     * Retrieves the player involved in the event.
     *
     * @return the {@code Player} instance that is performing the interaction in this event
     * @since 2.2.0
     */
    public Player getPlayer() {
        return player;
    }

    /**
     * Returns how the player clicked.
     *
     * @return the type of the click
     * @since 3.0.0
     */
    public ClickType getType() {
        return type;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(final boolean cancelled) {
        this.cancelled = cancelled;
    }
}
