package net.thenextlvl.effect;

import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The primitive operations every effect is built from; {@link Fiber} interprets them.
 */
final class Op {
    private Op() {
    }

    /**
     * Produces a value that is already known.
     */
    static final class Succeed<T extends @Nullable Object> extends Effect<T> {
        final T value;

        Succeed(final T value) {
            this.value = value;
        }
    }

    /**
     * Fails with a cause.
     */
    static final class Fail<T extends @Nullable Object> extends Effect<T> {
        final Cause cause;

        Fail(final Cause cause) {
            this.cause = Objects.requireNonNull(cause, "cause");
        }
    }

    /**
     * Calls user code on the thread the fiber currently runs on.
     */
    static final class Call<T extends @Nullable Object> extends Effect<T> {
        final Callable<? extends T> callable;

        Call(final Callable<? extends T> callable) {
            this.callable = Objects.requireNonNull(callable, "callable");
        }
    }

    /**
     * Runs a source effect, then the effect a function makes from its value.
     */
    static final class FlatMap<T extends @Nullable Object> extends Effect<T> {
        final Effect<?> source;
        final Function<@Nullable Object, ? extends Effect<?>> next;

        @SuppressWarnings("unchecked")
        <S extends @Nullable Object> FlatMap(final Effect<S> source, final Function<? super S, ? extends Effect<? extends T>> next) {
            this.source = Objects.requireNonNull(source, "source");
            this.next = (Function<@Nullable Object, ? extends Effect<?>>) (Function<?, ?>) Objects.requireNonNull(next, "next");
        }
    }

    /**
     * Runs a source effect, then continues with one of two functions depending on how it ended.
     */
    static final class Fold<T extends @Nullable Object> extends Effect<T> {
        final Effect<?> source;
        final Function<Cause, ? extends Effect<?>> failure;
        final Function<@Nullable Object, ? extends Effect<?>> success;
        final boolean catchesInterruption;

        @SuppressWarnings("unchecked")
        <S extends @Nullable Object> Fold(
                final Effect<S> source,
                final Function<Cause, ? extends Effect<? extends T>> failure,
                final Function<? super S, ? extends Effect<? extends T>> success,
                final boolean catchesInterruption
        ) {
            this.source = Objects.requireNonNull(source, "source");
            this.failure = Objects.requireNonNull(failure, "failure");
            this.success = (Function<@Nullable Object, ? extends Effect<?>>) (Function<?, ?>) Objects.requireNonNull(success, "success");
            this.catchesInterruption = catchesInterruption;
        }
    }

    /**
     * Moves the fiber to a context, unless it already is in it.
     */
    static final class Shift extends Effect<@Nullable Void> {
        static final Shift SYNC = new Shift(null, true);
        static final Shift ASYNC = new Shift(null, false);

        final @Nullable Context context;
        final boolean sync;

        Shift(@Nullable final Context context, final boolean sync) {
            this.context = context;
            this.sync = sync;
        }

        Context resolve(final EffectRuntime runtime) {
            if (context != null) return context;
            return sync ? runtime.sync() : runtime.async();
        }
    }

    /**
     * Suspends the fiber until a callback delivers its outcome.
     */
    static final class Async<T extends @Nullable Object> extends Effect<T> {
        final Registrar registrar;

        Async(final Registrar registrar) {
            this.registrar = Objects.requireNonNull(registrar, "registrar");
        }
    }

    /**
     * Runs a source effect without delivering interruptions; they are delivered after it.
     */
    static final class Uninterruptible<T extends @Nullable Object> extends Effect<T> {
        final Effect<T> source;

        Uninterruptible(final Effect<T> source) {
            this.source = Objects.requireNonNull(source, "source");
        }
    }

    /**
     * Starts the asynchronous part of an {@link Async} effect.
     */
    @FunctionalInterface
    interface Registrar {
        /**
         * Starts the work. {@code resume} must be called once with the outcome; later calls are ignored.
         *
         * @param fiber  the fiber that suspends
         * @param resume delivers the outcome
         * @return what to call when the fiber is interrupted while it waits, or {@code null}
         * @throws Throwable if the work could not be started
         */
        @Nullable
        Runnable register(Fiber<?> fiber, Consumer<Exit<?>> resume) throws Throwable;
    }
}
