package net.thenextlvl.effect;

import org.jetbrains.annotations.Contract;

import java.io.Serial;

/**
 * Thrown when a value is demanded from an effect that did not produce one, for example by
 * {@link Effect#await(java.time.Duration)}. {@link #getCause()} is the original problem.
 */
public final class EffectException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final transient Cause reason;

    /**
     * Creates an exception for the given cause.
     *
     * @param reason why the effect did not produce a value
     */
    public EffectException(final Cause reason) {
        super(message(reason), reason.error());
        this.reason = reason;
    }

    private static String message(final Cause reason) {
        final var detail = reason.error().getMessage();
        final var kind = switch (reason.kind()) {
            case FAILURE -> "Effect failed";
            case DEFECT -> "Effect failed unexpectedly";
            case INTERRUPTION -> "Effect was interrupted";
            case TIMEOUT -> "Effect timed out";
        };
        return detail == null ? kind + ": " + reason.error().getClass().getName() : kind + ": " + detail;
    }

    /**
     * Returns why the effect did not produce a value.
     *
     * @return the cause
     */
    @Contract(pure = true)
    public Cause reason() {
        return reason;
    }
}
