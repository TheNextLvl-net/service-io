package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;

/**
 * What a scenario does to the data of the service it checks. Background and startup runs only execute scenarios
 * that are {@link #isBackgroundSafe() background-safe}.
 */
public enum Impact {
    /**
     * The scenario only reads. Running it any number of times changes nothing.
     */
    READ_ONLY,
    /**
     * The scenario creates disposable state, such as an account for a random id, and removes it in its cleanup.
     * It must declare at least one cleanup step.
     */
    SELF_CLEANING,
    /**
     * The scenario touches real data. It only runs when a run explicitly allows it, never in the background.
     */
    MUTATING;

    /**
     * Returns whether scenarios with this impact may run unattended, in the background or at startup.
     *
     * @return {@code true} for {@link #READ_ONLY} and {@link #SELF_CLEANING}
     */
    @Contract(pure = true)
    public boolean isBackgroundSafe() {
        return this != MUTATING;
    }

    /**
     * Returns whether this impact is at most another one, in the order {@code READ_ONLY < SELF_CLEANING < MUTATING}.
     *
     * @param limit the highest impact allowed
     * @return {@code true} if this impact does not exceed {@code limit}
     */
    @Contract(pure = true)
    public boolean isAtMost(final Impact limit) {
        return compareTo(limit) <= 0;
    }
}
