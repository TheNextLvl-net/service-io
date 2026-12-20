package net.thenextlvl.effect;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * A running effect, returned by {@link Effect#runAsync()}.
 * <p>
 * Looking at the outcome ({@link #await}, {@link #onExit}, {@link #toFuture}, {@link #join}, or {@link #poll} once it
 * is done) or cancelling counts as observing it. If the run fails and the handle becomes unreachable without having
 * been observed, the failure is reported to the runtime's {@link Reporter}.
 *
 * @param <T> the type of the value
 */
public interface Handle<T extends @Nullable Object> {
    /**
     * Returns whether the run has ended.
     *
     * @return {@code true} once an outcome is available
     */
    boolean isDone();

    /**
     * Returns the outcome if the run has ended, without waiting.
     *
     * @return the outcome, or empty while it still runs
     */
    Optional<Exit<T>> poll();

    /**
     * Blocks until the run ends or the timeout passes. A timeout or an interruption of the calling thread does not
     * cancel the run; use {@link Effect#await(Duration)} to run and wait in one, which does.
     *
     * @param timeout how long to wait at most
     * @return the value
     * @throws EffectException if the run failed, the timeout passed ({@link Cause.Kind#TIMEOUT}), or the calling
     *                         thread was interrupted ({@link Cause.Kind#INTERRUPTION}, with the interrupt flag restored)
     */
    T await(Duration timeout) throws EffectException;

    /**
     * Interrupts the run. Steps that already started finish, no further step runs, and finalizers run.
     */
    void cancel();

    /**
     * Calls a callback with the outcome, on the thread that ends the run, or right away if it has ended.
     *
     * @param callback receives the outcome
     * @return this handle
     */
    @Contract("_ -> this")
    Handle<T> onExit(Consumer<? super Exit<T>> callback);

    /**
     * Returns a future completed with the outcome: with the value, or exceptionally with the cause's throwable.
     * Cancelling the future cancels the run.
     *
     * @return a new future
     */
    CompletableFuture<T> toFuture();

    /**
     * Returns an effect that waits for this run and produces its outcome. Interrupting the waiting effect does not
     * cancel this run.
     *
     * @return an effect waiting for this run
     */
    @Contract(pure = true)
    Effect<T> join();
}
