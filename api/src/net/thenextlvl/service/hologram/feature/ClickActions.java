package net.thenextlvl.service.hologram.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.hologram.action.ClickAction;
import net.thenextlvl.service.hologram.action.ClickType;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.Map;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} that do something themselves when a player
 * clicks them, and save that along with the hologram.
 * <pre>{@code
 * hologram.require(ClickActions.class).setClickActions(0, Map.of(
 *         ClickType.RIGHT, List.of(new ClickAction.PlayerCommand("shop"))
 * )).fork();
 * }</pre>
 * To run code of a plugin instead, use {@link Clickable}.
 *
 * @since 3.0.0
 */
public interface ClickActions extends Feature {
    /**
     * Returns what a page does when a player clicks it. Actions only the plugin itself has are left out.
     *
     * @param page the index of the page, 0 if the hologram has no pages
     * @return the actions in the order they run in, for each type of click that has any
     * @throws IndexOutOfBoundsException if there is no such page
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    Map<ClickType, List<ClickAction>> getClickActions(int page);

    /**
     * Replaces what a page does when a player clicks it, including the actions only the plugin itself has.
     *
     * @param page    the index of the page, 0 if the hologram has no pages
     * @param actions the actions in the order they run in, for each type of click
     * @return a lazy effect that produces whether something changed; it fails with an
     * {@link IndexOutOfBoundsException} if there is no such page
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setClickActions(int page, Map<ClickType, ? extends List<? extends ClickAction>> actions);
}
