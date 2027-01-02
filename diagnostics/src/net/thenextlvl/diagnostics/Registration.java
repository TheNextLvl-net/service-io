package net.thenextlvl.diagnostics;

/**
 * Undoes a registration with {@link Diagnostics}.
 *
 * @since 3.0.0
 */
@FunctionalInterface
public interface Registration extends AutoCloseable {
    /**
     * Removes what was registered. Calling it again does nothing.
     *
     * @since 3.0.0
     */
    void unregister();

    /**
     * Same as {@link #unregister()}.
     */
    @Override
    default void close() {
        unregister();
    }
}
