package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.Report;
import net.thenextlvl.diagnostics.ReportSink;
import net.thenextlvl.diagnostics.RunReport;
import net.thenextlvl.diagnostics.TextFormat;
import org.slf4j.Logger;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Logs reports to the console: problems as warnings with every step, other reports at debug level, and a summary of
 * each run, as a warning if it found problems, as info for the first healthy run and at debug level afterwards, so a
 * healthy server does not log every half hour.
 */
final class ConsoleSink implements ReportSink {
    private final AtomicBoolean first = new AtomicBoolean(true);
    private final Logger logger;

    ConsoleSink(final Logger logger) {
        this.logger = logger;
    }

    @Override
    public void scenarioFinished(final Report report) {
        if (report.isProblem()) logger.warn("{}", TextFormat.format(report));
        else logger.debug("{}", TextFormat.headline(report));
    }

    @Override
    public void runFinished(final RunReport report) {
        final var summary = TextFormat.summary(report);
        final var firstRun = first.getAndSet(false);
        if (!report.isHealthy()) logger.warn("{}", summary);
        else if (firstRun) logger.info("{}", summary);
        else logger.debug("{}", summary);
    }
}
