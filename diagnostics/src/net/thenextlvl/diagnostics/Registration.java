package net.thenextlvl.diagnostics;

/**
 * Undoes a registration with {@link Diagnostics}.
 */
@FunctionalInterface
public interface Registration extends AutoCloseable {
    /**
     * Removes what was registered. Calling it again does nothing.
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
