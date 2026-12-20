package net.thenextlvl.service.plugin.diagnostics;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.thenextlvl.diagnostics.Impact;
import net.thenextlvl.diagnostics.Report;
import net.thenextlvl.diagnostics.ReportSink;
import net.thenextlvl.diagnostics.RunReport;
import net.thenextlvl.diagnostics.Status;
import net.thenextlvl.i18n.ComponentBundle;

/**
 * Shows the reports of a {@code /service test} run to the sender: one line per scenario, the steps that went wrong
 * for problems, and a summary.
 */
final class CommandSink implements ReportSink {
    private final ComponentBundle bundle;
    private final Audience audience;
    private final boolean mutating;

    CommandSink(final ComponentBundle bundle, final Audience audience, final boolean mutating) {
        this.bundle = bundle;
        this.audience = audience;
        this.mutating = mutating;
    }

    @Override
    public void scenarioFinished(final Report report) {
        final var message = report.message();
        bundle.sendMessage(audience, "service.test.scenario",
                Placeholder.component("status", Messages.status(bundle, audience, report.status())),
                Placeholder.unparsed("subject", report.subject()),
                Placeholder.unparsed("scenario", report.scenario()),
                Placeholder.unparsed("duration", Messages.duration(report.duration())),
                Placeholder.unparsed("message", message == null || report.isProblem() ? "" : ": " + message));
        if (!report.isProblem()) return;
        report.steps().stream()
                .filter(step -> step.status().isProblem())
                .forEach(step -> bundle.sendMessage(audience, "service.test.step",
                        Placeholder.unparsed("step", step.name()),
                        Placeholder.component("status", Messages.status(bundle, audience, step.status())),
                        Placeholder.unparsed("message", step.message() == null ? "" : step.message())));
    }

    @Override
    public void runFinished(final RunReport report) {
        final var problems = report.problems().size();
        bundle.sendMessage(audience, "service.test.finished",
                Placeholder.unparsed("duration", Messages.duration(report.duration())),
                Placeholder.parsed("passed", String.valueOf(report.count(Status.PASSED))),
                Placeholder.parsed("problems", String.valueOf(problems)),
                Placeholder.parsed("skipped", String.valueOf(report.count(Status.SKIPPED))));
        if (mutating) return;
        final var skipped = report.reports().stream()
                .filter(scenario -> scenario.impact() == Impact.MUTATING && scenario.status() == Status.SKIPPED)
                .count();
        if (skipped > 0) bundle.sendMessage(audience, "service.test.mutating.skipped",
                Placeholder.parsed("count", String.valueOf(skipped)));
    }
}
