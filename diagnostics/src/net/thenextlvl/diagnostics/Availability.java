package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * Whether a {@link Requirement} is met: available with a value the steps can use, or unavailable with the reason the
 * scenario is skipped.
 *
 * @param <T> the type of the value
 * @since 3.0.0
 */
public sealed interface Availability<T extends @Nullable Object> {
    /**
     * Creates an availability for a met requirement.
     *
     * @param value what the steps can use, for example the player that was found
     * @param <T>   the type of the value
     * @return an available result
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static <T extends @Nullable Object> Availability<T> available(final T value) {
        return new Available<>(value);
    }

    /**
     * Creates an availability for a requirement that is not met.
     *
     * @param reason why, for example {@code "no player is online"}
     * @param <T>    the type of the value
     * @return an unavailable result
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static <T extends @Nullable Object> Availability<T> unavailable(final String reason) {
        return new Unavailable<>(reason);
    }

    /**
     * A met requirement.
     *
     * @param value what the steps can use
     * @param <T>   the type of the value
     * @since 3.0.0
     */
    record Available<T extends @Nullable Object>(T value) implements Availability<T> {
    }

    /**
     * A requirement that is not met.
     *
     * @param reason why the scenario is skipped
     * @param <T>    the type of the value
     * @since 3.0.0
     */
    record Unavailable<T extends @Nullable Object>(String reason) implements Availability<T> {
        /**
         * Creates an unavailable result.
         *
         * @param reason why the scenario is skipped
         * @since 3.0.0
         */
        public Unavailable {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
