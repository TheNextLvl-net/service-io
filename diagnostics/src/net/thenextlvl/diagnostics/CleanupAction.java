package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;

/**
 * Removes one thing a scenario created, given the value an earlier step stored under a {@link Key}.
 *
 * @param <T> the type of the value
 * @since 3.0.0
 */
@FunctionalInterface
public interface CleanupAction<T> {
    /**
     * Makes the effect that removes it.
     *
     * @param value the value stored under the key
     * @return the effect to run
     * @throws Exception if the cleanup cannot even start
     * @since 3.0.0
     */
    Effect<?> run(T value) throws Exception;
}
