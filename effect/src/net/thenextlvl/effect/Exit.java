package net.thenextlvl.effect;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * How a run of an effect ended: with a value or with a {@link Cause}.
 *
 * @param <T> the type of the value
 */
public sealed interface Exit<T extends @Nullable Object> {
    /**
     * Creates a successful exit.
     *
     * @param value the value
     * @param <T>   the type of the value
     * @return a successful exit
     */
    @Contract(value = "_ -> new", pure = true)
    static <T extends @Nullable Object> Exit<T> success(final T value) {
        return new Success<>(value);
    }

    /**
     * Creates a failed exit.
     *
     * @param cause why there is no value
     * @param <T>   the type of the value
     * @return a failed exit
     */
    @Contract(value = "_ -> new", pure = true)
    static <T extends @Nullable Object> Exit<T> failure(final Cause cause) {
        return new Failure<>(cause);
    }

    /**
     * Returns whether the run produced a value.
     *
     * @return {@code true} for a {@link Success}
     */
    @Contract(pure = true)
    boolean isSuccess();

    /**
     * Returns the value, or throws an {@link EffectException} carrying the cause.
     *
     * @return the value
     * @throws EffectException if the run failed
     */
    @Contract(pure = true)
    T getOrThrow() throws EffectException;

    /**
     * A run that produced a value.
     *
     * @param value the value
     * @param <T>   the type of the value
     */
    record Success<T extends @Nullable Object>(T value) implements Exit<T> {
        @Override
        public boolean isSuccess() {
            return true;
        }

        @Override
        public T getOrThrow() {
            return value;
        }
    }

    /**
     * A run that ended without a value.
     *
     * @param cause why there is no value
     * @param <T>   the type of the value
     */
    record Failure<T extends @Nullable Object>(Cause cause) implements Exit<T> {
        /**
         * Creates a failed exit.
         *
         * @param cause why there is no value
         */
        public Failure {
            Objects.requireNonNull(cause, "cause");
        }

        @Override
        public boolean isSuccess() {
            return false;
        }

        @Override
        public T getOrThrow() throws EffectException {
            throw new EffectException(cause);
        }
    }
}
