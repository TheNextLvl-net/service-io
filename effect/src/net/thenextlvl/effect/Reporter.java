package net.thenextlvl.effect;

import org.jetbrains.annotations.Contract;

import java.lang.System.Logger.Level;

/**
 * Receives the failures of effects whose outcome nobody observed, so that no problem goes unnoticed.
 * Implementations must be thread-safe and must not throw.
 */
@FunctionalInterface
public interface Reporter {
    /**
     * Reports a failure nobody observed.
     *
     * @param cause the failure
     */
    void report(Cause cause);

    /**
     * Returns a reporter that logs through {@link System.Logger} {@code net.thenextlvl.effect}: defects as errors,
     * everything else as warnings.
     *
     * @return the default reporter
     */
    @Contract(pure = true)
    static Reporter system() {
        final var logger = System.getLogger("net.thenextlvl.effect");
        return cause -> logger.log(
                cause.kind() == Cause.Kind.DEFECT ? Level.ERROR : Level.WARNING,
                describe(cause), cause.error()
        );
    }

    /**
     * Describes an unobserved failure in one line, for reporters that write to a log.
     *
     * @param cause the failure
     * @return a message such as {@code "An effect failed unexpectedly and nobody handled it"}
     */
    @Contract(pure = true)
    static String describe(final Cause cause) {
        return switch (cause.kind()) {
            case FAILURE -> "An effect failed and nobody handled it";
            case DEFECT -> "An effect failed unexpectedly and nobody handled it";
            case INTERRUPTION -> "An effect was interrupted before it finished: " + cause.error().getMessage();
            case TIMEOUT -> "An effect timed out and nobody handled it";
        };
    }
}
