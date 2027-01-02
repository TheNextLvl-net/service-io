package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Cause;
import dev.nonswag.effect.Context;
import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectRuntime;
import dev.nonswag.effect.Exit;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * One run of one scenario: evaluates the requirements, runs the steps under their deadlines, always runs the
 * cleanup, and records everything for the {@link Report}. All recording is guarded by one lock, and the first
 * outcome recorded for a step wins, so a step that finishes after its phase timed out cannot change the report.
 */
final class ScenarioRun {
    private static final Object NOT_RUN = new Object();
    private final Scenario scenario;
    private final RunOptions options;
    private final long runDeadlineAt;
    private final RunScope scope;
    private final Object lock = new Object();
    private final List<StepResult> requirementResults = new ArrayList<>();
    private final Map<Step, StepResult> results = new IdentityHashMap<>();
    private final Map<Step, List<String>> notes = new IdentityHashMap<>();
    private final long started = System.nanoTime();
    private @Nullable Step current;
    private long currentStarted;
    private @Nullable Step cleanupCurrent;
    private long cleanupStarted;
    private boolean ranSteps;
    private boolean mainClosed;
    private boolean cleanupClosed;
    private @Nullable String skipReason;
    private Status mainStatus = Status.PASSED;
    private @Nullable String mainMessage;
    private @Nullable String cleanupMessage;

    ScenarioRun(final Scenario scenario, final RunOptions options, final long runDeadlineAt) {
        this.scenario = scenario;
        this.options = options;
        this.runDeadlineAt = runDeadlineAt;
        this.scope = new RunScope(scenario, this::note);
    }

    Effect<Report> effect() {
        return requirements()
                .flatMap(proceed -> proceed ? testPhase().ensuring(cleanup()) : Effect.<@Nullable Void>succeed(null))
                .map(ignored -> report());
    }

    private Effect<Boolean> requirements() {
        Effect<Boolean> chain = Effect.succeed(true);
        for (final var requirement : scenario.requirements()) {
            chain = chain.flatMap(proceed -> evaluate(requirement).map(available -> proceed && available));
        }
        return chain.map(proceed -> {
            synchronized (lock) {
                return proceed && mainStatus == Status.PASSED;
            }
        });
    }

    private <T extends @Nullable Object> Effect<Boolean> evaluate(final Requirement<T> requirement) {
        return Effect.defer(() -> {
            final var start = System.nanoTime();
            return onWorker(Effect.of(requirement::evaluate)
                    .flatMap(effect -> Objects.requireNonNull(effect, "The requirement returned no effect")))
                    .timeout(options.requirementDeadline())
                    .exit()
                    .map(exit -> recordRequirement(requirement, exit, start));
        });
    }

    private <T extends @Nullable Object> boolean recordRequirement(
            final Requirement<T> requirement, final Exit<Availability<T>> exit, final long start
    ) {
        synchronized (lock) {
            final var elapsed = since(start);
            final Cause cause;
            if (exit instanceof Exit.Success<Availability<T>>(final var availability)) {
                if (availability instanceof Availability.Available<T>(final var value)) {
                    scope.provide(requirement, value);
                    requirementResults.add(new StepResult(
                            requirement.name(), Phase.REQUIREMENT, Status.PASSED, elapsed, null, List.of(), null
                    ));
                    return true;
                }
                if (availability instanceof Availability.Unavailable<T>(final var reason)) {
                    requirementResults.add(new StepResult(
                            requirement.name(), Phase.REQUIREMENT, Status.SKIPPED, elapsed, reason, List.of(), null
                    ));
                    if (skipReason == null)
                        skipReason = "requirement '" + requirement.name() + "' is not met: " + reason;
                    return false;
                }
                cause = Cause.defect(new IllegalStateException("The requirement produced no availability"));
            } else {
                cause = classify(((Exit.Failure<Availability<T>>) exit).cause());
            }
            final var status = statusOf(cause);
            final var message = describe(cause, options.requirementDeadline());
            requirementResults.add(
                    new StepResult(requirement.name(), Phase.REQUIREMENT, status, elapsed, message, List.of(), cause)
            );
            if (mainStatus == Status.PASSED) {
                mainStatus = status;
                mainMessage = "requirement '" + requirement.name() + "' "
                        + (status == Status.TIMED_OUT ? message : "could not be evaluated: " + message);
            }
            return false;
        }
    }

    private Effect<@Nullable Void> testPhase() {
        return Effect.defer(() -> {
            synchronized (lock) {
                ranSteps = true;
            }
            final var remaining = runDeadlineAt - System.nanoTime();
            final var byRun = remaining < Durations.nanos(scenario.deadline());
            final var limit = byRun ? Duration.ofNanos(Math.max(0, remaining)) : scenario.deadline();
            Effect<Boolean> chain = Effect.succeed(true);
            for (final var step : mainSteps()) {
                chain = chain.flatMap(passed -> passed ? runStep(step) : Effect.succeed(false));
            }
            return chain.timeout(limit).exit().map(exit -> {
                if (exit instanceof Exit.Failure<Boolean>(final var cause)) mainTimedOut(cause, limit, byRun);
                else closeMain();
                return null;
            });
        });
    }

    private Effect<@Nullable Void> cleanup() {
        final var steps = scenario.steps(Phase.CLEANUP);
        if (steps.isEmpty()) return Effect.succeed(null);
        return Effect.defer(() -> {
            Effect<@Nullable Void> chain = Effect.succeed(null);
            for (final var step : steps) chain = chain.flatMap(ignored -> runCleanup(step));
            return chain.timeout(scenario.cleanupDeadline()).exit().map(exit -> {
                if (exit instanceof Exit.Failure<?>(final var cause)) cleanupTimedOut(cause);
                else closeCleanup();
                return null;
            });
        });
    }

    private Effect<@Nullable Void> runCleanup(final Step step) {
        return Effect.defer(() -> {
            final var needs = step.needs();
            if (needs != null && scope.find(needs).isEmpty()) {
                synchronized (lock) {
                    if (!cleanupClosed)
                        results.put(step, new StepResult(step.name(), step.phase(), Status.SKIPPED, Duration.ZERO,
                                "nothing to clean up: '" + needs.name() + "' was never stored", List.of(), null));
                }
                return Effect.succeed(null);
            }
            return runStep(step).map(ignored -> null);
        });
    }

    private Effect<Boolean> runStep(final Step step) {
        return Effect.defer(() -> {
            final long start;
            synchronized (lock) {
                if (closed(step)) return Effect.succeed(false);
                start = System.nanoTime();
                if (step.phase() == Phase.CLEANUP) {
                    cleanupCurrent = step;
                    cleanupStarted = start;
                } else {
                    current = step;
                    currentStarted = start;
                }
            }
            final var condition = step.condition();
            return onWorker(Effect.of(() -> condition != null && !condition.test(scope)
                            ? Effect.succeed(NOT_RUN)
                            : Objects.requireNonNull(step.action().run(scope), "The step returned no effect"))
                    .<@Nullable Object>flatMap(effect -> effect))
                    .timeout(step.deadline())
                    .exit()
                    .map(exit -> finish(step, exit, start));
        });
    }

    private boolean finish(final Step step, final Exit<@Nullable Object> exit, final long start) {
        synchronized (lock) {
            if (closed(step) || results.containsKey(step)) return false;
            if (current == step) current = null;
            if (cleanupCurrent == step) cleanupCurrent = null;
            final var elapsed = since(start);
            if (exit instanceof Exit.Success<?>(final var value) && value == NOT_RUN) {
                results.put(step, new StepResult(
                        step.name(), step.phase(), Status.SKIPPED, elapsed, step.skipReason(), notesOf(step), null
                ));
                return true;
            }
            if (exit instanceof Exit.Success<?>(final var value)) {
                final var key = step.stores();
                if (key == null || value != null) {
                    if (key != null) scope.store(key, value);
                    results.put(step, new StepResult(
                            step.name(), step.phase(), Status.PASSED, elapsed, null, notesOf(step), null
                    ));
                    return true;
                }
                return fail(step, elapsed, Cause.failure(new IllegalStateException(
                        "produced no value to store under '" + key.name() + "'"
                )));
            }
            return fail(step, elapsed, classify(((Exit.Failure<@Nullable Object>) exit).cause()));
        }
    }

    private boolean fail(final Step step, final Duration elapsed, final Cause cause) {
        final var status = statusOf(cause);
        final var message = describe(cause, step.deadline());
        results.put(step, new StepResult(step.name(), step.phase(), status, elapsed, message, notesOf(step), cause));
        problem(step, status == Status.TIMED_OUT ? message : "failed: " + message, status);
        return false;
    }

    private void problem(final Step step, final String what, final Status status) {
        final var text = label(step) + " '" + step.name() + "' " + what;
        if (step.phase() == Phase.CLEANUP) {
            cleanupMessage = cleanupMessage == null ? text : cleanupMessage + "; " + text;
        } else if (mainStatus == Status.PASSED) {
            mainStatus = status;
            mainMessage = text;
        }
    }

    private void mainTimedOut(final Cause cause, final Duration limit, final boolean byRun) {
        synchronized (lock) {
            if (mainClosed) return;
            mainClosed = true;
            final var status = statusOf(cause);
            final var message = cause.kind() != Cause.Kind.TIMEOUT
                    ? describe(cause, limit)
                    : byRun
                            ? "timed out because the run's deadline of " + Durations.format(options.deadline())
                                    + " was reached"
                            : "timed out because the scenario took longer than " + Durations.format(limit);
            final var step = current;
            if (step != null && !results.containsKey(step)) {
                current = null;
                results.put(step, new StepResult(
                        step.name(), step.phase(), status, since(currentStarted), message, notesOf(step), cause
                ));
                problem(step, message, status);
            } else if (mainStatus == Status.PASSED) {
                mainStatus = status;
                mainMessage = "the scenario " + message;
            }
        }
    }

    private void cleanupTimedOut(final Cause cause) {
        synchronized (lock) {
            if (cleanupClosed) return;
            cleanupClosed = true;
            final var status = statusOf(cause);
            final var message = cause.kind() == Cause.Kind.TIMEOUT
                    ? "timed out because the cleanup took longer than " + Durations.format(scenario.cleanupDeadline())
                    : describe(cause, scenario.cleanupDeadline());
            final var step = cleanupCurrent;
            if (step != null && !results.containsKey(step)) {
                cleanupCurrent = null;
                results.put(step, new StepResult(
                        step.name(), step.phase(), status, since(cleanupStarted), message, notesOf(step), cause
                ));
                problem(step, message, status);
            } else {
                cleanupMessage = cleanupMessage == null
                        ? "the cleanup " + message
                        : cleanupMessage + "; the cleanup " + message;
            }
        }
    }

    private void closeMain() {
        synchronized (lock) {
            mainClosed = true;
        }
    }

    private void closeCleanup() {
        synchronized (lock) {
            cleanupClosed = true;
        }
    }

    private boolean closed(final Step step) {
        return step.phase() == Phase.CLEANUP ? cleanupClosed : mainClosed;
    }

    private void note(final String note) {
        synchronized (lock) {
            final var step = cleanupCurrent != null ? cleanupCurrent : current;
            if (step != null) notes.computeIfAbsent(step, ignored -> new ArrayList<>()).add(note);
        }
    }

    private List<String> notesOf(final Step step) {
        final var list = notes.get(step);
        return list == null ? List.of() : List.copyOf(list);
    }

    Report report() {
        synchronized (lock) {
            return build();
        }
    }

    /**
     * Builds the report of a run that was interrupted from the outside, for example because the run was cancelled or
     * the effect runtime closed. Cleanup that already ran is included.
     */
    Report interrupted() {
        return abort("was interrupted before it finished", null);
    }

    /**
     * Builds the report of a run that failed in a way the framework did not expect.
     */
    Report crashed(final Cause cause) {
        return abort("could not be completed: " + describe(classify(cause), Duration.ZERO), cause);
    }

    private Report abort(final String what, @Nullable final Cause cause) {
        synchronized (lock) {
            final var interruption = cause != null ? cause : Cause.interruption(what);
            final var step = current;
            if (step != null && !results.containsKey(step)) {
                current = null;
                results.put(step, new StepResult(step.name(), step.phase(), Status.FAILED, since(currentStarted),
                        what, notesOf(step), interruption));
                problem(step, what, Status.FAILED);
            }
            final var cleaning = cleanupCurrent;
            if (cleaning != null && !results.containsKey(cleaning)) {
                cleanupCurrent = null;
                results.put(cleaning, new StepResult(cleaning.name(), cleaning.phase(), Status.FAILED,
                        since(cleanupStarted), what, notesOf(cleaning), interruption));
                problem(cleaning, what, Status.FAILED);
            }
            mainClosed = true;
            cleanupClosed = true;
            if (mainStatus == Status.PASSED) {
                mainStatus = Status.FAILED;
                mainMessage = "the scenario " + what;
            }
            return build();
        }
    }

    private Report build() {
        final var steps = new ArrayList<>(requirementResults);
        var cleanupIncomplete = false;
        if (ranSteps) {
            for (final var step : mainSteps()) {
                final var result = results.get(step);
                steps.add(result != null ? result : notRun(step, "not run because an earlier step did not pass"));
            }
            for (final var step : scenario.steps(Phase.CLEANUP)) {
                final var result = results.get(step);
                if (result == null) cleanupIncomplete = true;
                steps.add(result != null ? result : notRun(step, "not run because the cleanup did not finish"));
            }
        }
        final Status status;
        final List<String> messages = new ArrayList<>();
        if (cleanupMessage != null || cleanupIncomplete) {
            status = Status.CLEANUP_FAILED;
            if (mainStatus != Status.PASSED && mainMessage != null) messages.add(mainMessage);
            messages.add(cleanupMessage != null ? cleanupMessage : "the cleanup did not finish");
            messages.add("state may have been left behind");
        } else if (mainStatus != Status.PASSED) {
            status = mainStatus;
            if (mainMessage != null) messages.add(mainMessage);
        } else if (skipReason != null) {
            status = Status.SKIPPED;
            messages.add(skipReason);
        } else {
            status = Status.PASSED;
        }
        return new Report(scenario.subject(), scenario.name(), scenario.description(), scenario.impact(), status,
                messages.isEmpty() ? null : String.join("; ", messages), steps, since(started));
    }

    /**
     * Starts an effect on a fresh async task. A timeout runs its effect on the calling thread until the first wait,
     * so without this hop a step that blocks without switching context would delay its own timeout.
     */
    private static <T extends @Nullable Object> Effect<T> onWorker(final Effect<T> effect) {
        return effect.on(FreshTask.INSTANCE);
    }

    /**
     * The async context, as a context that is never the current one, so switching to it always starts a new task.
     */
    private static final class FreshTask implements Context {
        static final FreshTask INSTANCE = new FreshTask();

        @Override
        public String name() {
            return "fresh async task";
        }

        @Override
        public boolean isCurrent() {
            return false;
        }

        @Override
        public void dispatch(final Runnable task, final Consumer<? super Throwable> rejected) {
            EffectRuntime.current().async().dispatch(task, rejected);
        }
    }

    private List<Step> mainSteps() {
        return Stream.concat(scenario.steps(Phase.SETUP).stream(), scenario.steps(Phase.TEST).stream()).toList();
    }

    private static StepResult notRun(final Step step, final String reason) {
        return new StepResult(step.name(), step.phase(), Status.SKIPPED, Duration.ZERO, reason, List.of(), null);
    }

    private static String label(final Step step) {
        return switch (step.phase()) {
            case REQUIREMENT -> "requirement";
            case SETUP -> "setup step";
            case TEST -> "step";
            case CLEANUP -> "cleanup step";
        };
    }

    private static Duration since(final long start) {
        return Duration.ofNanos(System.nanoTime() - start);
    }

    private static Status statusOf(final Cause cause) {
        return cause.kind() == Cause.Kind.TIMEOUT ? Status.TIMED_OUT : Status.FAILED;
    }

    private static Cause classify(final Cause cause) {
        return cause.error() instanceof CheckFailure ? Cause.failure(cause.error()) : cause;
    }

    static String describe(final Cause cause, final Duration limit) {
        final var error = cause.error();
        return switch (cause.kind()) {
            case TIMEOUT -> ("Timed out after " + limit).equals(error.getMessage())
                    ? "timed out after " + Durations.format(limit)
                    : "timed out: " + text(error);
            case INTERRUPTION -> "interrupted: " + text(error);
            case FAILURE -> text(error);
            case DEFECT -> "unexpected " + error.getClass().getSimpleName()
                    + (error.getMessage() == null || error.getMessage().isBlank() ? "" : ": " + error.getMessage());
        };
    }

    private static String text(final Throwable error) {
        final var message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    static Report skipped(final Scenario scenario, final String reason) {
        return of(scenario, Status.SKIPPED, reason);
    }

    static Report of(final Scenario scenario, final Status status, final String message) {
        return new Report(scenario.subject(), scenario.name(), scenario.description(), scenario.impact(), status,
                message, List.of(), Duration.ZERO);
    }
}
