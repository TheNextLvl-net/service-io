package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;

/**
 * Removes one thing a scenario created, given the value an earlier step stored under a {@link Key}.
 *
 * @param <T> the type of the value
 */
@FunctionalInterface
public interface CleanupAction<T> {
    /**
     * Makes the effect that removes it.
     *
     * @param value the value stored under the key
     * @return the effect to run
     * @throws Exception if the cleanup cannot even start
     */
    Effect<?> run(T value) throws Exception;
}
