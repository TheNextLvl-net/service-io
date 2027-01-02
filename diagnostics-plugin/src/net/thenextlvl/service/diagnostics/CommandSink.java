package net.thenextlvl.service.diagnostics;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.thenextlvl.diagnostics.Impact;
import net.thenextlvl.diagnostics.Report;
import net.thenextlvl.diagnostics.ReportSink;
import net.thenextlvl.diagnostics.RunReport;
import net.thenextlvl.diagnostics.Status;
import org.bukkit.command.CommandSender;

import java.time.Duration;
import java.util.Locale;

/**
 * Shows the reports of a run to the sender of the command: one line per scenario, the steps that went wrong, and a
 * summary.
 */
record CommandSink(CommandSender sender, boolean mutating) implements ReportSink {
    @Override
    public void scenarioFinished(final Report report) {
        final var message = report.message();
        sender.sendRichMessage(
                status(report.status())
                        + " <gray><subject> <dark_gray>/</dark_gray> <white><scenario></white> <dark_gray>(<duration>)</dark_gray><message>",
                Placeholder.unparsed("subject", report.subject()),
                Placeholder.unparsed("scenario", report.scenario()),
                Placeholder.unparsed("duration", format(report.duration())),
                Placeholder.unparsed("message", message == null || report.isProblem() ? "" : ": " + message)
        );
        if (!report.isProblem()) return;
        report.steps().stream()
                .filter(step -> step.status().isProblem())
                .forEach(step -> sender.sendRichMessage(
                        "<dark_gray>  - <gray><step></gray> " + status(step.status())
                                + ": <red><message>",
                        Placeholder.unparsed("step", step.name()),
                        Placeholder.unparsed("message", step.message() == null ? "" : step.message())
                ));
    }

    @Override
    public void runFinished(final RunReport report) {
        sender.sendRichMessage(
                "<gray>Diagnostics finished in <green><duration></green>: <green><passed></green> passed, "
                        + "<red><problems></red> with problems, <yellow><skipped></yellow> skipped",
                Placeholder.unparsed("duration", format(report.duration())),
                Placeholder.unparsed("passed", String.valueOf(report.count(Status.PASSED))),
                Placeholder.unparsed("problems", String.valueOf(report.problems().size())),
                Placeholder.unparsed("skipped", String.valueOf(report.count(Status.SKIPPED)))
        );
        if (mutating) return;
        final var skipped = report.reports().stream()
                .filter(scenario -> scenario.impact() == Impact.MUTATING && scenario.status() == Status.SKIPPED)
                .count();
        if (skipped > 0)
            sender.sendRichMessage(
                    "<gray><yellow><count></yellow> scenario(s) that change real data were "
                            + "skipped, add <yellow>--mutating</yellow> to run them too",
                    Placeholder.unparsed("count", String.valueOf(skipped))
            );
    }

    private static String status(final Status status) {
        final var color = switch (status) {
            case PASSED -> "green";
            case SKIPPED -> "yellow";
            case FAILED, TIMED_OUT -> "red";
            case CLEANUP_FAILED -> "dark_red";
        };
        return "<" + color + ">" + status.name().toLowerCase(Locale.ROOT).replace('_', ' ') + "</" + color + ">";
    }

    private static String format(final Duration duration) {
        final var millis = duration.toMillis();
        if (millis < 1000) return millis + "ms";
        if (millis < 60_000) return String.format(Locale.ROOT, "%.1fs", millis / 1000d);
        return (millis / 60_000) + "m " + (millis % 60_000) / 1000 + "s";
    }
}
