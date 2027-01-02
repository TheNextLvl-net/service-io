package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;

import java.lang.System.Logger.Level;
import java.util.List;
import java.util.Objects;

/**
 * Receives the reports of runs, for example to log them, notify administrators or show them to a command sender.
 * <p>
 * Every scenario a run selects reaches every sink exactly once, including scenarios that were skipped, timed out
 * before they started, or were interrupted. Sinks are called on the thread that finished the scenario, possibly from
 * several threads at once, so implementations must be thread-safe and quick; hand slow work, such as sending
 * messages on the server thread, to another context. A sink that throws is logged and does not affect other sinks or
 * the run; if it throws for a problem, the problem is logged as well.
 *
 * @since 3.0.0
 */
@FunctionalInterface
public interface ReportSink {
    /**
     * Called when a run starts, before any scenario runs.
     *
     * @param scenarios the scenarios the run will evaluate, in order
     * @since 3.0.0
     */
    default void runStarted(final List<Scenario> scenarios) {
    }

    /**
     * Called when a scenario has a report, including its cleanup.
     *
     * @param report the report
     * @since 3.0.0
     */
    void scenarioFinished(Report report);

    /**
     * Called when a run ends. Not called if the run itself is cancelled.
     *
     * @param report the report of the whole run
     * @since 3.0.0
     */
    default void runFinished(final RunReport report) {
    }

    /**
     * Returns a sink that logs: problems as warnings with every step, other reports as one debug line, and a summary
     * of each run, as warning if it found problems and as info otherwise. Formatted with {@link TextFormat}.
     *
     * @param logger the logger
     * @return a new sink
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static ReportSink logging(final System.Logger logger) {
        Objects.requireNonNull(logger, "logger");
        return new ReportSink() {
            @Override
            public void scenarioFinished(final Report report) {
                if (report.isProblem()) logger.log(Level.WARNING, TextFormat.format(report));
                else logger.log(Level.DEBUG, TextFormat.headline(report));
            }

            @Override
            public void runFinished(final RunReport report) {
                logger.log(report.isHealthy() ? Level.INFO : Level.WARNING, TextFormat.summary(report));
            }
        };
    }
}
