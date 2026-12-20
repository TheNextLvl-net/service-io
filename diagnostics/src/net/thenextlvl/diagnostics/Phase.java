package net.thenextlvl.diagnostics;

/**
 * The part of a scenario a step belongs to. A scenario evaluates its requirements, then runs its setup and test
 * steps in order, then always its cleanup steps.
 */
public enum Phase {
    /**
     * The evaluation of a {@link Requirement}.
     */
    REQUIREMENT,
    /**
     * Prepares what the test steps need. A failure here fails the scenario like a failed test step.
     */
    SETUP,
    /**
     * The checks the scenario is about.
     */
    TEST,
    /**
     * Removes what the scenario created. Runs after the other steps whether they passed, failed or timed out.
     */
    CLEANUP
}
