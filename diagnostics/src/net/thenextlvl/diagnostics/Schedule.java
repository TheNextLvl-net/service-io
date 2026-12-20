package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Objects;

/**
 * When {@link Diagnostics#schedule(Schedule)} evaluates the background-safe scenarios: once after a delay, and then
 * optionally again at an interval. Immutable.
 *
 * <pre>{@code
 * Schedule.after(Duration.ofSeconds(30)).every(Duration.ofMinutes(30))
 * }</pre>
 *
 * @param delay    how long to wait before the first run
 * @param interval how long to wait between the end of one run and the start of the next; {@code null} to run once
 * @param options  how to run; mutating scenarios never run on a schedule, whatever these options allow
 */
public record Schedule(Duration delay, @Nullable Duration interval, RunOptions options) {
    /**
     * Creates a schedule.
     *
     * @param delay    how long to wait before the first run, not negative
     * @param interval how long to wait between runs, positive, or {@code null} to run once
     * @param options  how to run
     */
    public Schedule {
        Objects.requireNonNull(delay, "delay");
        if (delay.isNegative()) throw new IllegalArgumentException("delay must not be negative: " + delay);
        if (interval != null && (interval.isNegative() || interval.isZero())) {
            throw new IllegalArgumentException("interval must be positive: " + interval);
        }
        Objects.requireNonNull(options, "options");
    }

    /**
     * Creates a schedule that runs once after a delay, with {@link RunOptions#defaults() default options}.
     *
     * @param delay how long to wait before the run
     * @return a new schedule
     */
    @Contract(value = "_ -> new", pure = true)
    public static Schedule after(final Duration delay) {
        return new Schedule(delay, null, RunOptions.defaults());
    }

    /**
     * Returns a schedule that runs again after each run, waiting {@code interval} in between.
     *
     * @param interval how long to wait between runs
     * @return a new schedule
     */
    @Contract(value = "_ -> new", pure = true)
    public Schedule every(final Duration interval) {
        return new Schedule(delay, Objects.requireNonNull(interval, "interval"), options);
    }

    /**
     * Returns a schedule with other run options.
     *
     * @param options how to run
     * @return a new schedule
     */
    @Contract(value = "_ -> new", pure = true)
    public Schedule withOptions(final RunOptions options) {
        return new Schedule(delay, interval, options);
    }
}
