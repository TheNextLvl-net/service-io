package net.thenextlvl.effect;

import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

/**
 * Shared implementations of waiting for and converting fibers.
 */
final class Effects {
    private Effects() {
    }

    /**
     * Blocks until a fiber ends, at most for the timeout.
     *
     * @param awaiter  the awaiter the fiber hands its continuations to, if the caller started it with one
     * @param deadline the {@link System#nanoTime()} to give up at
     * @param owned    whether the caller owns the fiber, in which case a timeout or interruption cancels it
     */
    static <T extends @Nullable Object> T await(final Fiber<T> fiber, final Awaiter awaiter, final long deadline, final Duration timeout, final boolean owned) {
        if (!owned) fiber.attach(awaiter);
        fiber.observe(exit -> awaiter.wake());
        final Exit<T> exit;
        try {
            exit = awaiter.await(fiber, deadline);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            fiber.detach(awaiter);
            if (owned) fiber.interrupt("The awaiting thread was interrupted");
            throw new EffectException(Cause.interruption("The awaiting thread was interrupted"));
        }
        fiber.detach(awaiter);
        if (exit == null) {
            if (owned) fiber.interrupt("Timed out after " + timeout);
            throw new EffectException(Cause.timeout(timeout));
        }
        return exit.getOrThrow();
    }


    /**
     * Awaits an effect that is only one step. The step runs on the calling thread and nothing can interrupt or time out
     * a step, so there is nothing to wait for.
     */
    static <T extends @Nullable Object> T call(final Callable<? extends T> callable) {
        try {
            return callable.call();
        } catch (final Throwable t) {
            throw new EffectException(Cause.of(t));
        }
    }

    /**
     * Returns a future completed with a fiber's outcome; cancelling it cancels the fiber.
     */
    static <T extends @Nullable Object> CompletableFuture<T> toFuture(final Fiber<T> fiber) {
        final var future = new CompletableFuture<T>();
        fiber.observe(exit -> {
            if (exit instanceof Exit.Success<T>(final var value)) future.complete(value);
            else if (exit instanceof Exit.Failure<T>(final var cause)) future.completeExceptionally(cause.error());
        });
        future.whenComplete((value, error) -> {
            if (error instanceof CancellationException && fiber.exitNow() == null)
                fiber.interrupt("The future was cancelled");
        });
        return future;
    }

    /**
     * Returns an effect that waits for a fiber's outcome.
     */
    static <T extends @Nullable Object> Effect<T> join(final Fiber<T> fiber) {
        return new Op.Async<>((parent, resume) -> {
            fiber.observe(resume::accept);
            return null;
        });
    }
}
