package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;

import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Formats reports as plain text for logs.
 *
 * <pre>
 * [FAILED] economy: SomeEconomy / account lifecycle (1.2s): step 'deposit' failed: insufficient funds
 *   passed     setup    pick an unused id (2ms)
 *   passed     step     create account (12ms)
 *   failed     step     deposit (3ms): insufficient funds
 *   skipped    step     balance is 10: not run because an earlier step did not pass
 *   passed     cleanup  delete account (5ms)
 * </pre>
 *
 * @since 3.0.0
 */
public final class TextFormat {
    private TextFormat() {
    }

    /**
     * Formats a report in one line: status, subject, scenario, duration and message.
     *
     * @param report the report
     * @return the line
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static String headline(final Report report) {
        final var line = new StringBuilder()
                .append('[').append(report.status()).append("] ")
                .append(report.subject()).append(" / ").append(report.scenario())
                .append(" (").append(Durations.format(report.duration())).append(')');
        if (report.message() != null) line.append(": ").append(report.message());
        return line.toString();
    }

    /**
     * Formats a report with one line per requirement and step, including notes.
     *
     * @param report the report
     * @return the lines, separated by {@code \n}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static String format(final Report report) {
        final var text = new StringBuilder(headline(report));
        for (final var step : report.steps()) {
            text.append("\n  ").append(pad(step.status().name().toLowerCase(), 10))
                    .append(' ').append(pad(label(step.phase()), 8))
                    .append(' ').append(step.name());
            if (step.status() != Status.SKIPPED)
                text.append(" (").append(Durations.format(step.duration())).append(')');
            if (step.message() != null) text.append(": ").append(step.message());
            for (final var note : step.notes()) text.append("\n      ").append(note);
        }
        return text.toString();
    }

    /**
     * Summarizes a run in one line, such as
     * {@code "Diagnostics finished in 2.3s: 5 scenarios, 3 passed, 1 failed, 1 skipped"}.
     *
     * @param report the run report
     * @return the line
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static String summary(final RunReport report) {
        final var counts = Arrays.stream(Status.values())
                .filter(status -> report.count(status) > 0)
                .map(status -> report.count(status) + " " + status.name().toLowerCase().replace('_', ' '))
                .collect(Collectors.joining(", "));
        final var total = report.reports().size();
        return "Diagnostics finished in " + Durations.format(report.duration()) + ": "
                + total + (total == 1 ? " scenario" : " scenarios")
                + (counts.isEmpty() ? "" : ", " + counts)
                + (report.deadlineReached() ? " (the run's deadline was reached)" : "");
    }

    /**
     * Formats a run: the summary, every problem in full and every other report in one line.
     *
     * @param report the run report
     * @return the lines, separated by {@code \n}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static String format(final RunReport report) {
        final var text = new StringBuilder(summary(report));
        for (final var scenario : report.reports()) {
            text.append('\n').append(scenario.isProblem() ? format(scenario) : headline(scenario));
        }
        return text.toString();
    }

    private static String label(final Phase phase) {
        return switch (phase) {
            case REQUIREMENT -> "requires";
            case SETUP -> "setup";
            case TEST -> "step";
            case CLEANUP -> "cleanup";
        };
    }

    private static String pad(final String text, final int width) {
        return text.length() >= width ? text : text + " ".repeat(width - text.length());
    }
}
