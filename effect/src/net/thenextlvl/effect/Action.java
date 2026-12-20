package net.thenextlvl.effect;

/**
 * A step without a result that may throw, like {@link Runnable} but allowing checked exceptions.
 */
@FunctionalInterface
public interface Action {
    /**
     * Performs the step.
     *
     * @throws Exception if the step fails
     */
    void run() throws Exception;
}
