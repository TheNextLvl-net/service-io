package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;

import java.time.Duration;
import java.util.Objects;

/**
 * How a run evaluates its scenarios. Immutable; start from {@link #defaults()}.
 *
 * @param parallelism         how many subjects are evaluated at the same time; the scenarios of one subject always
 *                            run one after another, and mutating scenarios run one at a time after all others
 * @param deadline            how long the run may take; no scenario starts after it, and running scenarios time
 *                            out when it passes, but still get their full cleanup deadline
 * @param requirementDeadline how long the evaluation of one requirement may take
 * @param maxImpact           the highest impact a scenario may have to run; others are skipped
 * @since 3.0.0
 */
public record RunOptions(int parallelism, Duration deadline, Duration requirementDeadline, Impact maxImpact) {
    private static final RunOptions DEFAULTS = new RunOptions(
            4, Duration.ofMinutes(5), Duration.ofSeconds(10), Impact.SELF_CLEANING
    );

    /**
     * Creates run options.
     *
     * @param parallelism         how many subjects are evaluated at the same time, at least one
     * @param deadline            how long the run may take, positive
     * @param requirementDeadline how long the evaluation of one requirement may take, positive
     * @param maxImpact           the highest impact a scenario may have to run
     * @since 3.0.0
     */
    public RunOptions {
        if (parallelism < 1) throw new IllegalArgumentException("parallelism must be at least 1: " + parallelism);
        requirePositive(deadline, "deadline");
        requirePositive(requirementDeadline, "requirementDeadline");
        Objects.requireNonNull(maxImpact, "maxImpact");
    }

    private static void requirePositive(final Duration duration, final String what) {
        Objects.requireNonNull(duration, what);
        if (duration.isNegative() || duration.isZero()) {
            throw new IllegalArgumentException(what + " must be positive: " + duration);
        }
    }

    /**
     * Returns the default options: 4 subjects in parallel, a deadline of 5 minutes, 10 seconds per requirement, and
     * only {@link Impact#isBackgroundSafe() background-safe} scenarios.
     *
     * @return the default options
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static RunOptions defaults() {
        return DEFAULTS;
    }

    /**
     * Returns options with another parallelism.
     *
     * @param parallelism how many subjects are evaluated at the same time
     * @return new options
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public RunOptions withParallelism(final int parallelism) {
        return new RunOptions(parallelism, deadline, requirementDeadline, maxImpact);
    }

    /**
     * Returns options with another run deadline.
     *
     * @param deadline how long the run may take
     * @return new options
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public RunOptions withDeadline(final Duration deadline) {
        return new RunOptions(parallelism, deadline, requirementDeadline, maxImpact);
    }

    /**
     * Returns options with another requirement deadline.
     *
     * @param requirementDeadline how long the evaluation of one requirement may take
     * @return new options
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public RunOptions withRequirementDeadline(final Duration requirementDeadline) {
        return new RunOptions(parallelism, deadline, requirementDeadline, maxImpact);
    }

    /**
     * Returns options with another highest impact.
     *
     * @param maxImpact the highest impact a scenario may have to run
     * @return new options
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public RunOptions withMaxImpact(final Impact maxImpact) {
        return new RunOptions(parallelism, deadline, requirementDeadline, maxImpact);
    }

    /**
     * Returns options that also run {@link Impact#MUTATING mutating} scenarios. Only use this when the server owner
     * explicitly asked for it.
     *
     * @return new options
     * @since 3.0.0
     */
    @Contract(value = "-> new", pure = true)
    public RunOptions allowMutating() {
        return withMaxImpact(Impact.MUTATING);
    }
}
