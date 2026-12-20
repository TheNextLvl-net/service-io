package net.thenextlvl.diagnostics;

import java.lang.System.Logger.Level;
import java.util.List;

/**
 * Delivers reports to sinks without letting a sink break the run, and logs problems no sink could take.
 */
final class Publisher {
    static final System.Logger LOGGER = System.getLogger("net.thenextlvl.diagnostics");

    private final List<ReportSink> sinks;

    Publisher(final List<ReportSink> sinks) {
        this.sinks = List.copyOf(sinks);
    }

    void started(final List<Scenario> scenarios) {
        for (final var sink : sinks) {
            try {
                sink.runStarted(scenarios);
            } catch (final Throwable t) {
                LOGGER.log(Level.ERROR, "A diagnostics sink failed when a run started", t);
            }
        }
    }

    void scenario(final Report report) {
        if (sinks.isEmpty()) {
            if (report.isProblem()) LOGGER.log(Level.WARNING, TextFormat.format(report));
            return;
        }
        var lost = false;
        for (final var sink : sinks) {
            try {
                sink.scenarioFinished(report);
            } catch (final Throwable t) {
                lost = true;
                LOGGER.log(Level.ERROR, "A diagnostics sink failed to take the report of " + report.subject()
                        + " / " + report.scenario(), t);
            }
        }
        if (lost && report.isProblem()) LOGGER.log(Level.WARNING, TextFormat.format(report));
    }

    void finished(final RunReport report) {
        if (sinks.isEmpty()) {
            if (!report.isHealthy()) LOGGER.log(Level.WARNING, TextFormat.summary(report));
            return;
        }
        for (final var sink : sinks) {
            try {
                sink.runFinished(report);
            } catch (final Throwable t) {
                LOGGER.log(Level.ERROR, "A diagnostics sink failed when a run finished", t);
            }
        }
    }
}
