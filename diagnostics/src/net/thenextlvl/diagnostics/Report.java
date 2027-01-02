package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * The outcome of one run of a scenario. Immutable.
 *
 * @param subject     the subject of the scenario
 * @param scenario    the name of the scenario
 * @param description what the scenario checks
 * @param impact      what the scenario does to the data of its subject
 * @param status      the overall outcome
 * @param message     what went wrong, or why it was skipped; {@code null} if it passed
 * @param steps       the results of the requirements and of every declared step, in order; steps that did not run
 *                    are {@link Status#SKIPPED} with the reason
 * @param duration    how long the run took, cleanup included
 * @since 3.0.0
 */
public record Report(
        String subject,
        String scenario,
        String description,
        Impact impact,
        Status status,
        @Nullable String message,
        List<StepResult> steps,
        Duration duration
) {
    /**
     * Creates a report.
     *
     * @param subject     the subject of the scenario
     * @param scenario    the name of the scenario
     * @param description what the scenario checks
     * @param impact      what the scenario does to the data of its subject
     * @param status      the overall outcome
     * @param message     what went wrong, or why it was skipped
     * @param steps       the results of the requirements and steps
     * @param duration    how long the run took
     * @since 3.0.0
     */
    public Report {
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(scenario, "scenario");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(impact, "impact");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(duration, "duration");
        steps = List.copyOf(steps);
    }

    /**
     * Returns whether the server owner must be told about this report.
     *
     * @return {@code true} if the status {@link Status#isProblem() is a problem}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public boolean isProblem() {
        return status.isProblem();
    }

    /**
     * Returns the results of the steps of one phase.
     *
     * @param phase the phase
     * @return the results, in order
     * @since 3.0.0
     */
    @Contract(pure = true)
    public @Unmodifiable List<StepResult> steps(final Phase phase) {
        return steps.stream().filter(step -> step.phase() == phase).toList();
    }

    /**
     * Returns this report without what differs between runs that behave the same, see
     * {@link StepResult#normalized()}. Two runs of an idempotent scenario have equal normalized reports.
     *
     * @return a normalized copy
     * @since 3.0.0
     */
    @Contract(value = "-> new", pure = true)
    public Report normalized() {
        return new Report(subject, scenario, description, impact, status, message,
                steps.stream().map(StepResult::normalized).toList(), Duration.ZERO);
    }
}
