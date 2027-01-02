package net.thenextlvl.diagnostics;

import java.io.Serial;

/**
 * Thrown by {@link Expect} when a check does not hold. Reports show its message as is and count it as an expected
 * failure, not as a bug.
 *
 * @since 3.0.0
 */
public final class CheckFailure extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates a failure.
     *
     * @param message what did not hold
     * @since 3.0.0
     */
    public CheckFailure(final String message) {
        super(message, null, false, false);
    }
}
