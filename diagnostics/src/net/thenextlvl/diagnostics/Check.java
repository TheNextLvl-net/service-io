package net.thenextlvl.diagnostics;

/**
 * A step without an effect of its own: it runs on an async worker and passes if it returns normally. Use
 * {@link Expect} to fail it with a readable message.
 *
 * @since 3.0.0
 */
@FunctionalInterface
public interface Check {
    /**
     * Performs the check.
     *
     * @param scope the state of this scenario run
     * @throws Exception if the check fails
     * @since 3.0.0
     */
    void run(Scope scope) throws Exception;
}
