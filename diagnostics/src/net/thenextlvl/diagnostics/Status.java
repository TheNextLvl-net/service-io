package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;

/**
 * The outcome of a scenario or of one of its steps.
 *
 * @since 3.0.0
 */
public enum Status {
    /**
     * Everything finished in time and every check held.
     *
     * @since 3.0.0
     */
    PASSED,
    /**
     * A step failed, or a requirement could not be evaluated.
     *
     * @since 3.0.0
     */
    FAILED,
    /**
     * A step, the scenario or the run did not finish within its deadline.
     *
     * @since 3.0.0
     */
    TIMED_OUT,
    /**
     * Did not run: a requirement was not met, an earlier step did not pass, or the run did not allow it.
     *
     * @since 3.0.0
     */
    SKIPPED,
    /**
     * The cleanup failed or timed out, so state the scenario created may have been left behind. Only scenarios have
     * this status; a failed cleanup step is {@link #FAILED} or {@link #TIMED_OUT}.
     *
     * @since 3.0.0
     */
    CLEANUP_FAILED;

    /**
     * Returns whether this outcome is a problem the server owner must be told about.
     *
     * @return {@code true} for {@link #FAILED}, {@link #TIMED_OUT} and {@link #CLEANUP_FAILED}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public boolean isProblem() {
        return this == FAILED || this == TIMED_OUT || this == CLEANUP_FAILED;
    }
}
