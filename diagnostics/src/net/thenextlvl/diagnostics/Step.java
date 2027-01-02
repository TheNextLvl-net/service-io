package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Objects;

/**
 * One step of a {@link Scenario}: a name, the phase it belongs to and the deadline it must finish within.
 *
 * @since 3.0.0
 */
public final class Step {
    private final String name;
    private final Phase phase;
    private final @Nullable Duration deadline;
    private final @Nullable Key<?> stores;
    private final @Nullable Key<?> needs;
    private final StepAction<?> action;
    private final @Nullable StepCondition condition;
    private final @Nullable String skipReason;

    Step(
            final String name, final Phase phase, @Nullable final Duration deadline,
            @Nullable final Key<?> stores, @Nullable final Key<?> needs, final StepAction<?> action
    ) {
        this(name, phase, deadline, stores, needs, action, null, null);
    }

    private Step(
            final String name, final Phase phase, @Nullable final Duration deadline,
            @Nullable final Key<?> stores, @Nullable final Key<?> needs, final StepAction<?> action,
            @Nullable final StepCondition condition, @Nullable final String skipReason
    ) {
        this.name = Objects.requireNonNull(name, "name");
        this.phase = Objects.requireNonNull(phase, "phase");
        this.deadline = deadline;
        this.stores = stores;
        this.needs = needs;
        this.action = Objects.requireNonNull(action, "action");
        this.condition = condition;
        this.skipReason = skipReason;
    }

    /**
     * Returns the name of the step.
     *
     * @return the name
     * @since 3.0.0
     */
    @Contract(pure = true)
    public String name() {
        return name;
    }

    /**
     * Returns the phase the step belongs to.
     *
     * @return {@link Phase#SETUP}, {@link Phase#TEST} or {@link Phase#CLEANUP}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public Phase phase() {
        return phase;
    }

    /**
     * Returns how long the step may take before it fails with {@link Status#TIMED_OUT}.
     *
     * @return the deadline
     * @since 3.0.0
     */
    @Contract(pure = true)
    public Duration deadline() {
        return Objects.requireNonNull(deadline, "deadline");
    }

    @Nullable
    Duration declaredDeadline() {
        return deadline;
    }

    @Nullable
    Key<?> stores() {
        return stores;
    }

    @Nullable
    Key<?> needs() {
        return needs;
    }

    StepAction<?> action() {
        return action;
    }

    @Nullable
    StepCondition condition() {
        return condition;
    }

    String skipReason() {
        return Objects.requireNonNullElse(skipReason, "its condition does not hold");
    }

    Step withDeadline(final Duration deadline) {
        return new Step(name, phase, deadline, stores, needs, action, condition, skipReason);
    }

    Step withCondition(final StepCondition condition, final String reason) {
        return new Step(name, phase, deadline, stores, needs, action, condition, reason);
    }

    @Override
    @Contract(pure = true)
    public String toString() {
        return "Step[" + phase + " " + name + "]";
    }
}
