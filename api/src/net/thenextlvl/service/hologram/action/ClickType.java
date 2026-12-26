package net.thenextlvl.service.hologram.action;

import org.jetbrains.annotations.Contract;

/**
 * How a player clicks a hologram.
 *
 * @since 3.0.0
 */
public enum ClickType {
    /**
     * An attack.
     */
    LEFT,
    /**
     * An interaction.
     */
    RIGHT,
    /**
     * An attack while sneaking.
     */
    SHIFT_LEFT,
    /**
     * An interaction while sneaking.
     */
    SHIFT_RIGHT;

    /**
     * Returns the type of a click.
     *
     * @param left  whether it is an attack
     * @param shift whether the player is sneaking
     * @return the type
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static ClickType of(final boolean left, final boolean shift) {
        if (left) return shift ? SHIFT_LEFT : LEFT;
        return shift ? SHIFT_RIGHT : RIGHT;
    }
}
