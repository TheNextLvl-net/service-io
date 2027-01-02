package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Cause;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * The outcome of one step or requirement of a scenario run.
 *
 * @param name     the name of the step or requirement
 * @param phase    the phase it belongs to
 * @param status   {@link Status#PASSED}, {@link Status#FAILED}, {@link Status#TIMED_OUT} or {@link Status#SKIPPED}
 * @param duration how long it took; zero if it did not run
 * @param message  what went wrong, or why it was skipped; {@code null} if it passed
 * @param notes    the notes the step added with {@link Scope#note(String)}
 * @param cause    the failure behind {@code message}, if there was one
 * @since 3.0.0
 */
public record StepResult(
        String name,
        Phase phase,
        Status status,
        Duration duration,
        @Nullable String message,
        List<String> notes,
        @Nullable Cause cause
) {
    /**
     * Creates a step result.
     *
     * @param name     the name of the step or requirement
     * @param phase    the phase it belongs to
     * @param status   the outcome
     * @param duration how long it took
     * @param message  what went wrong, or why it was skipped
     * @param notes    the notes the step added
     * @param cause    the failure behind {@code message}
     * @since 3.0.0
     */
    public StepResult {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(phase, "phase");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(duration, "duration");
        if (status == Status.CLEANUP_FAILED) throw new IllegalArgumentException("Steps cannot have status " + status);
        notes = List.copyOf(notes);
    }

    /**
     * Returns this result without what differs between runs that behave the same: the duration becomes zero and the
     * cause is dropped, the message stays. Use it to compare runs.
     *
     * @return a normalized copy
     * @since 3.0.0
     */
    @Contract(value = "-> new", pure = true)
    public StepResult normalized() {
        return new StepResult(name, phase, status, Duration.ZERO, message, notes, null);
    }
}
