package net.thenextlvl.service.action;

import org.jetbrains.annotations.Contract;

/**
 * How a player clicks a hologram or character.
 *
 * @since 3.0.0
 */
public enum ClickType {
    /**
     * An attack.
     *
     * @since 3.0.0
     */
    LEFT,
    /**
     * An interaction.
     *
     * @since 3.0.0
     */
    RIGHT,
    /**
     * An attack while sneaking.
     *
     * @since 3.0.0
     */
    SHIFT_LEFT,
    /**
     * An interaction while sneaking.
     *
     * @since 3.0.0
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

    /**
     * Checks whether this is an attack, no matter whether the player sneaks.
     *
     * @return {@code true} for {@link #LEFT} and {@link #SHIFT_LEFT}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public boolean isLeft() {
        return this == LEFT || this == SHIFT_LEFT;
    }

    /**
     * Checks whether this is an interaction, no matter whether the player sneaks.
     *
     * @return {@code true} for {@link #RIGHT} and {@link #SHIFT_RIGHT}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public boolean isRight() {
        return !isLeft();
    }
}
