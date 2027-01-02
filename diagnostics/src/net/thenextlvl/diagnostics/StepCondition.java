package net.thenextlvl.diagnostics;

/**
 * Decides whether a step runs, for example because the provider claims a capability the step needs. See
 * {@link Scenario.Builder#onlyIf(StepCondition, String)}.
 *
 * @since 3.0.0
 */
@FunctionalInterface
public interface StepCondition {
    /**
     * Returns whether the step runs. Evaluated when it is the step's turn, on the step's async worker task, within the
     * step's deadline.
     *
     * @param scope the state of this scenario run
     * @return {@code true} to run the step, {@code false} to skip it
     * @throws Exception if the condition cannot be evaluated, which fails the step
     * @since 3.0.0
     */
    boolean test(Scope scope) throws Exception;
}
