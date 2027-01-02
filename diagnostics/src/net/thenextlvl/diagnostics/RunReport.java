package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * The outcome of a run of several scenarios. Immutable.
 *
 * @param startedAt       when the run started
 * @param duration        how long the run took
 * @param reports         one report per selected scenario, in registration order
 * @param deadlineReached whether the run's deadline passed before every scenario finished
 * @since 3.0.0
 */
public record RunReport(Instant startedAt, Duration duration, List<Report> reports, boolean deadlineReached) {
    /**
     * Creates a run report.
     *
     * @param startedAt       when the run started
     * @param duration        how long the run took
     * @param reports         one report per selected scenario
     * @param deadlineReached whether the run's deadline passed before every scenario finished
     * @since 3.0.0
     */
    public RunReport {
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(duration, "duration");
        reports = List.copyOf(reports);
    }

    /**
     * Returns how many scenarios ended with a status.
     *
     * @param status the status
     * @return the number of reports with {@code status}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public long count(final Status status) {
        return reports.stream().filter(report -> report.status() == status).count();
    }

    /**
     * Returns the reports the server owner must be told about.
     *
     * @return the reports whose status {@link Status#isProblem() is a problem}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public @Unmodifiable List<Report> problems() {
        return reports.stream().filter(Report::isProblem).toList();
    }

    /**
     * Returns whether no scenario reported a problem.
     *
     * @return {@code true} if {@link #problems()} is empty
     * @since 3.0.0
     */
    @Contract(pure = true)
    public boolean isHealthy() {
        return reports.stream().noneMatch(Report::isProblem);
    }

    /**
     * Returns this run report without what differs between runs that behave the same, see
     * {@link Report#normalized()}.
     *
     * @return a normalized copy
     * @since 3.0.0
     */
    @Contract(value = "-> new", pure = true)
    public RunReport normalized() {
        return new RunReport(
                Instant.EPOCH, Duration.ZERO, reports.stream().map(Report::normalized).toList(), deadlineReached
        );
    }
}
