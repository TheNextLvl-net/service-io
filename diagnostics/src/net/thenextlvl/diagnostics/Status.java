package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;

/**
 * The outcome of a scenario or of one of its steps.
 */
public enum Status {
    /**
     * Everything finished in time and every check held.
     */
    PASSED,
    /**
     * A step failed, or a requirement could not be evaluated.
     */
    FAILED,
    /**
     * A step, the scenario or the run did not finish within its deadline.
     */
    TIMED_OUT,
    /**
     * Did not run: a requirement was not met, an earlier step did not pass, or the run did not allow it.
     */
    SKIPPED,
    /**
     * The cleanup failed or timed out, so state the scenario created may have been left behind. Only scenarios have
     * this status; a failed cleanup step is {@link #FAILED} or {@link #TIMED_OUT}.
     */
    CLEANUP_FAILED;

    /**
     * Returns whether this outcome is a problem the server owner must be told about.
     *
     * @return {@code true} for {@link #FAILED}, {@link #TIMED_OUT} and {@link #CLEANUP_FAILED}
     */
    @Contract(pure = true)
    public boolean isProblem() {
        return this == FAILED || this == TIMED_OUT || this == CLEANUP_FAILED;
    }
}
