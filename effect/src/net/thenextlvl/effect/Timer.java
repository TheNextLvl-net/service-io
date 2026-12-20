package net.thenextlvl.effect;

import java.time.Duration;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * The shared timer behind delays and timeouts. Its thread only hands work back to the fiber's context and never
 * runs user code.
 */
final class Timer {
    private static final ScheduledThreadPoolExecutor EXECUTOR = create();

    private Timer() {
    }

    private static ScheduledThreadPoolExecutor create() {
        final var executor = new ScheduledThreadPoolExecutor(1, runnable -> {
            final var thread = new Thread(runnable, "effect-timer");
            thread.setDaemon(true);
            return thread;
        });
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }

    /**
     * Runs a task after a delay.
     *
     * @param delay the delay
     * @param task  the task, which must be quick and must not throw
     * @return cancels the task if it has not run yet
     */
    static Runnable schedule(final Duration delay, final Runnable task) {
        final var nanos = saturatedNanos(delay);
        final var future = EXECUTOR.schedule(task, nanos, TimeUnit.NANOSECONDS);
        return () -> future.cancel(false);
    }

    /**
     * Converts a duration to nanoseconds, saturating instead of overflowing.
     *
     * @param duration the duration
     * @return the nanoseconds, at least zero
     */
    static long saturatedNanos(final Duration duration) {
        if (duration.isNegative()) return 0;
        try {
            return duration.toNanos();
        } catch (final ArithmeticException e) {
            return Long.MAX_VALUE;
        }
    }
}
