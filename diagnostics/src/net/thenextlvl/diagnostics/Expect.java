package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

/**
 * Checks for steps that fail with a readable message. Every method throws a {@link CheckFailure}, which is
 * unchecked, so they can be used in lambdas such as {@code map} and {@code tap}.
 *
 * @since 3.0.0
 */
public final class Expect {
    private Expect() {
    }

    /**
     * Fails unless a condition holds.
     *
     * @param condition the condition
     * @param message   what is wrong if it does not hold
     * @throws CheckFailure if {@code condition} is false
     * @since 3.0.0
     */
    @Contract("false, _ -> fail")
    public static void that(final boolean condition, final String message) {
        if (!condition) throw new CheckFailure(message);
    }

    /**
     * Fails unless two values are equal. Big decimals are compared numerically, so {@code 10} equals {@code 10.00}.
     *
     * @param expected the expected value
     * @param actual   the actual value
     * @param what     what the values are, such as {@code "balance"}
     * @param <T>      the type of the values
     * @return {@code actual}
     * @throws CheckFailure if the values differ
     * @since 3.0.0
     */
    @Contract("_, null, _ -> null; _, _, _ -> param2")
    public static <T extends @Nullable Object> T equal(final T expected, final T actual, final String what) {
        final var same = expected instanceof final BigDecimal left && actual instanceof final BigDecimal right
                ? left.compareTo(right) == 0
                : Objects.equals(expected, actual);
        if (!same) throw new CheckFailure(what + ": expected " + expected + " but was " + actual);
        return actual;
    }

    /**
     * Fails unless a value is present.
     *
     * @param value the value
     * @param what  what the value is, such as {@code "account"}
     * @param <T>   the type of the value
     * @return the value
     * @throws CheckFailure if {@code value} is empty
     * @since 3.0.0
     */
    public static <T> T present(final Optional<T> value, final String what) {
        return value.orElseThrow(() -> new CheckFailure(what + ": expected a value but there was none"));
    }

    /**
     * Fails unless a value is absent.
     *
     * @param value the value
     * @param what  what the value is, such as {@code "account"}
     * @throws CheckFailure if {@code value} is present
     * @since 3.0.0
     */
    public static void absent(final Optional<?> value, final String what) {
        value.ifPresent(present -> {
            throw new CheckFailure(what + ": expected none but there was " + present);
        });
    }

    /**
     * Fails unconditionally.
     *
     * @param message what is wrong
     * @return never returns; declared so that {@code throw Expect.fail(...)} compiles where a value is needed
     * @throws CheckFailure always
     * @since 3.0.0
     */
    @Contract("_ -> fail")
    public static CheckFailure fail(final String message) {
        throw new CheckFailure(message);
    }
}
