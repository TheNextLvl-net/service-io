package net.thenextlvl.service.diagnostics;

import net.thenextlvl.diagnostics.Report;
import net.thenextlvl.diagnostics.ReportSink;
import net.thenextlvl.diagnostics.TextFormat;
import org.slf4j.Logger;

/**
 * Logs problems with every step and note, no matter who started the run.
 */
record ConsoleSink(Logger logger) implements ReportSink {
    @Override
    public void scenarioFinished(final Report report) {
        if (report.isProblem()) logger.warn("{}", TextFormat.format(report));
    }
}
