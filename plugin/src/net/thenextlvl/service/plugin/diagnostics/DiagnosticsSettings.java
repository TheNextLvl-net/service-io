package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.RunOptions;
import net.thenextlvl.diagnostics.Schedule;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * How ServiceIO runs its diagnostics in the background. ServiceIO has no configuration file, so each setting is read
 * from a system property, such as {@code -Dserviceio.diagnostics.interval=1h}; invalid values are reported and replaced
 * by the default.
 *
 * <ul>
 *     <li>{@code serviceio.diagnostics.enabled}: whether to run in the background, {@code true} by default</li>
 *     <li>{@code serviceio.diagnostics.delay}: how long after startup the first run starts, 30 seconds by default</li>
 *     <li>{@code serviceio.diagnostics.interval}: how long to wait between runs, 30 minutes by default</li>
 *     <li>{@code serviceio.diagnostics.deadline}: how long one run may take, 5 minutes by default</li>
 *     <li>{@code serviceio.diagnostics.parallelism}: how many scenarios run at once, 4 by default</li>
 * </ul>
 * <p>
 * Durations are a number of seconds, a number with the unit {@code ms}, {@code s}, {@code m}, {@code h} or {@code d},
 * or an ISO-8601 duration such as {@code PT45M}.
 *
 * @param enabled     whether to run in the background
 * @param delay       how long after startup the first run starts
 * @param interval    how long to wait between runs
 * @param deadline    how long one run may take
 * @param parallelism how many scenarios run at once
 */
public record DiagnosticsSettings(boolean enabled, Duration delay, Duration interval, Duration deadline,
                                  int parallelism) {
    /**
     * The prefix of every system property.
     */
    public static final String PREFIX = "serviceio.diagnostics.";

    /**
     * The defaults: enabled, first run after 30 seconds, then every 30 minutes, 5 minutes per run, 4 at once.
     */
    public static final DiagnosticsSettings DEFAULTS = new DiagnosticsSettings(true,
            Duration.ofSeconds(30), Duration.ofMinutes(30), Duration.ofMinutes(5), 4);

    /**
     * Reads the settings from the system properties.
     *
     * @param invalid receives a message for each invalid value
     * @return the settings
     */
    public static DiagnosticsSettings fromSystemProperties(final Consumer<String> invalid) {
        return read(System::getProperty, invalid);
    }

    /**
     * Reads the settings.
     *
     * @param properties looks up a property by its full name, or returns {@code null} if it is not set
     * @param invalid    receives a message for each invalid value
     * @return the settings
     */
    public static DiagnosticsSettings read(final Function<String, @Nullable String> properties, final Consumer<String> invalid) {
        final var reader = new Reader(properties, invalid);
        return new DiagnosticsSettings(
                reader.bool("enabled", DEFAULTS.enabled()),
                reader.duration("delay", DEFAULTS.delay(), true),
                reader.duration("interval", DEFAULTS.interval(), false),
                reader.duration("deadline", DEFAULTS.deadline(), false),
                reader.positive("parallelism", DEFAULTS.parallelism())
        );
    }

    /**
     * Returns the background schedule these settings describe.
     *
     * @return the schedule
     */
    @Contract(value = "-> new", pure = true)
    public Schedule schedule() {
        return Schedule.after(delay).every(interval).withOptions(RunOptions.defaults()
                .withDeadline(deadline)
                .withParallelism(parallelism));
    }

    private record Reader(Function<String, @Nullable String> properties, Consumer<String> invalid) {
        @Nullable String value(final String name) {
            final var value = properties.apply(PREFIX + name);
            return value == null || value.isBlank() ? null : value.strip();
        }

        boolean bool(final String name, final boolean fallback) {
            final var value = value(name);
            if (value == null) return fallback;
            if (value.equalsIgnoreCase("true")) return true;
            if (value.equalsIgnoreCase("false")) return false;
            return reject(name, value, "true or false", fallback);
        }

        int positive(final String name, final int fallback) {
            final var value = value(name);
            if (value == null) return fallback;
            try {
                final var number = Integer.parseInt(value);
                if (number > 0) return number;
            } catch (final NumberFormatException ignored) {
            }
            return reject(name, value, "a positive whole number", fallback);
        }

        Duration duration(final String name, final Duration fallback, final boolean zeroAllowed) {
            final var value = value(name);
            if (value == null) return fallback;
            final var parsed = parse(value);
            if (parsed != null && !parsed.isNegative() && (zeroAllowed || !parsed.isZero())) return parsed;
            return reject(name, value, zeroAllowed ? "a duration such as 30s, 5m or PT1H" : "a positive duration such as 30s, 5m or PT1H", fallback);
        }

        private <T> T reject(final String name, final String value, final String expected, final T fallback) {
            invalid.accept("Ignoring " + PREFIX + name + "=" + value + ": expected " + expected + ", using " + fallback);
            return fallback;
        }

        private static @Nullable Duration parse(final String value) {
            final var lower = value.toLowerCase(Locale.ROOT);
            try {
                if (lower.startsWith("p")) return Duration.parse(value);
                if (lower.endsWith("ms"))
                    return Duration.ofMillis(Long.parseLong(lower.substring(0, lower.length() - 2)));
                final var unit = lower.charAt(lower.length() - 1);
                if (Character.isDigit(unit)) return Duration.ofSeconds(Long.parseLong(lower));
                final var amount = Long.parseLong(lower.substring(0, lower.length() - 1));
                return switch (unit) {
                    case 's' -> Duration.ofSeconds(amount);
                    case 'm' -> Duration.ofMinutes(amount);
                    case 'h' -> Duration.ofHours(amount);
                    case 'd' -> Duration.ofDays(amount);
                    default -> null;
                };
            } catch (final NumberFormatException | DateTimeParseException | ArithmeticException e) {
                return null;
            }
        }
    }
}
