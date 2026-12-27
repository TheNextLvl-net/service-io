package net.thenextlvl.service.character.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.action.ClickAction;
import net.thenextlvl.service.action.ClickType;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.Map;

/**
 * Supported by {@link net.thenextlvl.service.character.Character characters} that do something themselves when a player clicks them, and save
 * that along with the character.
 * <pre>{@code
 * character.require(ClickActions.class).setClickActions(Map.of(
 *         ClickType.RIGHT, List.of(new ClickAction.PlayerCommand("shop"))
 * )).fork();
 * }</pre>
 * To run code of a plugin instead, listen to
 * {@link net.thenextlvl.service.character.event.PlayerInteractCharacterEvent}.
 *
 * @since 3.0.0
 */
public interface ClickActions extends Feature {
    /**
     * Returns what the character does when a player clicks it. Actions only the plugin itself has are left out.
     *
     * @return the actions in the order they run in, for each type of click that has any
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    Map<ClickType, List<ClickAction>> getClickActions();

    /**
     * Replaces what the character does when a player clicks it, including the actions only the plugin itself has.
     * <p>
     * A plugin that does not tell whether a player sneaks runs the actions of {@link ClickType#LEFT} and
     * {@link ClickType#RIGHT} for players who sneak as well, and has no others for them.
     *
     * @param actions the actions in the order they run in, for each type of click
     * @return a lazy effect that produces whether something changed; it fails with an
     * {@link UnsupportedOperationException} if the plugin does not have one of the actions, and changes nothing then
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setClickActions(Map<ClickType, ? extends List<? extends ClickAction>> actions);
}
