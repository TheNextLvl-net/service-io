package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;

import java.util.Objects;

/**
 * Which registered scenarios a run evaluates.
 *
 * @since 3.0.0
 */
@FunctionalInterface
public interface Selection {
    /**
     * Returns whether a scenario is selected.
     *
     * @param scenario the scenario
     * @return {@code true} to evaluate it
     * @since 3.0.0
     */
    boolean includes(Scenario scenario);

    /**
     * Selects every scenario. Mutating ones still only run if the {@link RunOptions#maxImpact()} allows it.
     *
     * @return a selection
     * @since 3.0.0
     */
    @Contract(pure = true)
    static Selection all() {
        return scenario -> true;
    }

    /**
     * Selects the scenarios that may run unattended: {@link Impact#READ_ONLY read-only} and
     * {@link Impact#SELF_CLEANING self-cleaning} ones.
     *
     * @return a selection
     * @since 3.0.0
     */
    @Contract(pure = true)
    static Selection backgroundSafe() {
        return scenario -> scenario.impact().isBackgroundSafe();
    }

    /**
     * Selects the scenarios of a subject.
     *
     * @param subject the subject
     * @return a selection
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    static Selection subject(final String subject) {
        Objects.requireNonNull(subject, "subject");
        return scenario -> scenario.subject().equals(subject);
    }

    /**
     * Selects one scenario.
     *
     * @param subject the subject of the scenario
     * @param name    the name of the scenario
     * @return a selection
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    static Selection scenario(final String subject, final String name) {
        Objects.requireNonNull(subject, "subject");
        Objects.requireNonNull(name, "name");
        return scenario -> scenario.subject().equals(subject) && scenario.name().equals(name);
    }

    /**
     * Selects the scenarios both selections select.
     *
     * @param other the other selection
     * @return a selection
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    default Selection and(final Selection other) {
        Objects.requireNonNull(other, "other");
        return scenario -> includes(scenario) && other.includes(scenario);
    }

    /**
     * Selects the scenarios either selection selects.
     *
     * @param other the other selection
     * @return a selection
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    default Selection or(final Selection other) {
        Objects.requireNonNull(other, "other");
        return scenario -> includes(scenario) || other.includes(scenario);
    }
}
