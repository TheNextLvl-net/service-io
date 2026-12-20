package net.thenextlvl.effect;

import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Starts work that reports its outcome through a callback, for {@link Effect#callback(Callback)}.
 *
 * @param <T> the type of the value
 */
@FunctionalInterface
public interface Callback<T extends @Nullable Object> {
    /**
     * Starts the work. Called each time the effect runs, on the thread that runs it.
     * <p>
     * {@code resume} must eventually be called with the outcome, from any thread, also from within this method. Only
     * the first call counts; later calls are ignored.
     *
     * @param resume delivers the outcome
     * @return what to do when the effect is interrupted while it waits, such as cancelling the work, or {@code null}
     * if there is nothing to do; not called once the outcome was delivered
     * @throws Exception if the work could not be started, which fails the effect like an exception thrown by
     *                   {@link Effect#of}
     */
    @Nullable
    Action register(Consumer<Exit<T>> resume) throws Exception;
}
