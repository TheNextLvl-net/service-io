package net.thenextlvl.diagnostics;

import java.time.Duration;

/**
 * Formats durations for people, such as {@code 250ms}, {@code 1.5s} or {@code 2m 30s}.
 */
final class Durations {
    private Durations() {
    }

    static String format(final Duration duration) {
        final var millis = duration.toMillis();
        if (millis < 1000) return millis + "ms";
        if (millis < 60_000) {
            final var tenths = millis / 100;
            return tenths % 10 == 0 ? tenths / 10 + "s" : tenths / 10 + "." + tenths % 10 + "s";
        }
        final var seconds = millis / 1000;
        if (seconds < 3600) return seconds % 60 == 0 ? seconds / 60 + "m" : seconds / 60 + "m " + seconds % 60 + "s";
        final var minutes = seconds / 60;
        return minutes % 60 == 0 ? minutes / 60 + "h" : minutes / 60 + "h " + minutes % 60 + "m";
    }

    static long nanos(final Duration duration) {
        if (duration.isNegative()) return 0;
        try {
            return duration.toNanos();
        } catch (final ArithmeticException e) {
            return Long.MAX_VALUE / 4;
        }
    }
}
