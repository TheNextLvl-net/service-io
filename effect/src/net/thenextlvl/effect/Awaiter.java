package net.thenextlvl.effect;

import org.jspecify.annotations.Nullable;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * A thread blocked in an await. Continuations of the awaited fiber pass through it: when the waiting thread is in
 * the context a continuation needs, it runs the continuation itself instead of waiting for a context it blocks.
 */
final class Awaiter {
    private static final Runnable WAKE = () -> {
    };

    private volatile @Nullable LinkedBlockingQueue<Runnable> queue;
    private boolean open = true;

    /**
     * Hands a continuation to the waiting thread.
     *
     * @return {@code false} if the thread stopped waiting, in which case the caller dispatches it normally
     */
    boolean offer(final Context context, final Runnable task, final Consumer<Throwable> rejected) {
        synchronized (this) {
            if (!open) return false;
            queue().add(new Pending(context, task, rejected));
            return true;
        }
    }

    /**
     * Wakes the waiting thread, for example because the fiber completed.
     */
    void wake() {
        queue().add(WAKE);
    }

    /**
     * Waits for a fiber, running the continuations it hands over, until it completes or the deadline passes.
     *
     * @return the outcome, or {@code null} if the deadline passed first
     * @throws InterruptedException if the waiting thread was interrupted
     */
    <T extends @Nullable Object> @Nullable Exit<T> await(final Fiber<T> fiber, final long deadline) throws InterruptedException {
        try {
            while (true) {
                final var exit = fiber.exitNow();
                if (exit != null) return exit;
                final var remaining = deadline - System.nanoTime();
                if (remaining <= 0) return null;
                final var next = queue().poll(remaining, TimeUnit.NANOSECONDS);
                if (next instanceof Pending pending) {
                    if (pending.context.isCurrent()) pending.task.run();
                    else pending.context.dispatch(pending.task, pending.rejected);
                }
            }
        } finally {
            close();
        }
    }

    /**
     * Returns the queue, which is only created once a thread has to wait or gets something to run.
     */
    private LinkedBlockingQueue<Runnable> queue() {
        final var existing = queue;
        if (existing != null) return existing;
        synchronized (this) {
            final var created = queue;
            if (created != null) return created;
            return queue = new LinkedBlockingQueue<>();
        }
    }

    /**
     * Hands what is left, and everything offered from now on, back to its context.
     */
    void close() {
        synchronized (this) {
            open = false;
        }
        final var pendings = queue;
        if (pendings == null) return;
        Runnable next;
        while ((next = pendings.poll()) != null) {
            if (next instanceof Pending pending) pending.context.dispatch(pending.task, pending.rejected);
        }
    }

    private record Pending(Context context, Runnable task, Consumer<Throwable> rejected) implements Runnable {
        @Override
        public void run() {
            task.run();
        }
    }
}
