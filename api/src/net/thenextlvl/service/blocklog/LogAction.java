package net.thenextlvl.service.blocklog;

/**
 * What can be done to a block or a container.
 *
 * @since 3.0.0
 */
public enum LogAction {
    /**
     * A block was placed.
     *
     * @since 3.0.0
     */
    PLACE,
    /**
     * A block was destroyed.
     *
     * @since 3.0.0
     */
    DESTROY,
    /**
     * An item was put into a container.
     *
     * @since 3.0.0
     */
    DEPOSIT,
    /**
     * An item was taken out of a container.
     *
     * @since 3.0.0
     */
    WITHDRAW
}
