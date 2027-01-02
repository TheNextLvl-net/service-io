package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Cause;
import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectRuntime;
import dev.nonswag.effect.Exit;
import dev.nonswag.effect.Handle;
import org.jspecify.annotations.Nullable;

import java.lang.System.Logger.Level;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * One run of a selection of scenarios. Subjects are handed to a bounded number of workers; each worker evaluates
 * the scenarios of one subject after another. Every scenario runs in a fiber of its own, so that nothing a scenario
 * does, not even an interruption, reaches the worker or the other scenarios.
 */
final class DiagnosticRun {
    private static final Duration GRACE = Duration.ofSeconds(10);

    private final List<Scenario> selected;
    private final RunOptions options;
    private final Publisher publisher;
    private final Set<String> busy;
    private final Map<Handle<Report>, Scenario> active;
    private final Instant startedAt = Instant.now();
    private final long started = System.nanoTime();
    private final long deadlineAt;
    private final Queue<List<Scenario>> groups = new ConcurrentLinkedQueue<>();
    private final List<Scenario> exclusive = new ArrayList<>();
    private final Map<Scenario, Report> reports = Collections.synchronizedMap(new IdentityHashMap<>());
    private final Set<Scenario> launched = Collections.newSetFromMap(
            Collections.synchronizedMap(new IdentityHashMap<>())
    );
    private final AtomicBoolean deadlineReached = new AtomicBoolean();

    DiagnosticRun(
            final List<Scenario> selected, final RunOptions options, final Publisher publisher, final Set<String> busy,
            final Map<Handle<Report>, Scenario> active
    ) {
        this.active = active;
        this.selected = List.copyOf(selected);
        this.options = options;
        this.publisher = publisher;
        this.busy = busy;
        this.deadlineAt = started + Durations.nanos(options.deadline());
        final var bySubject = new LinkedHashMap<String, List<Scenario>>();
        for (final var scenario : this.selected) {
            if (scenario.impact() == Impact.MUTATING) exclusive.add(scenario);
            else bySubject.computeIfAbsent(scenario.subject(), ignored -> new ArrayList<>()).add(scenario);
        }
        groups.addAll(bySubject.values());
    }

    Effect<RunReport> effect() {
        publisher.started(selected);
        final var workers = new ArrayList<Effect<@Nullable Void>>();
        final var count = Math.min(options.parallelism(), groups.size());
        for (var i = 0; i < count; i++) workers.add(worker());
        return Effect.all(workers).flatMap(ignored -> exclusive()).timeout(hardLimit()).exit().map(this::finish);
    }

    private Effect<@Nullable Void> exclusive() {
        Effect<@Nullable Void> chain = Effect.succeed(null);
        for (final var scenario : exclusive) chain = chain.flatMap(ignored -> group(List.of(scenario)));
        return chain;
    }

    private Duration hardLimit() {
        final var longestTail = selected.stream()
                .map(scenario -> options.requirementDeadline().multipliedBy(scenario.requirements().size())
                        .plus(scenario.cleanupDeadline()))
                .max(Duration::compareTo)
                .orElse(Duration.ZERO);
        return options.deadline().plus(longestTail).plus(GRACE);
    }

    private Effect<@Nullable Void> worker() {
        return Effect.<@Nullable List<Scenario>>async(groups::poll)
                .flatMap(group -> group == null ? Effect.succeed(null) : group(group).flatMap(ignored -> worker()));
    }

    private Effect<@Nullable Void> group(final List<Scenario> group) {
        final var subject = group.getFirst().subject();
        return Effect.defer(() -> {
            if (!busy.add(subject)) {
                for (final var scenario : group) {
                    launched.add(scenario);
                    deliver(scenario,
                            ScenarioRun.skipped(scenario, "another run is evaluating " + subject + " right now"));
                }
                return Effect.succeed(null);
            }
            Effect<@Nullable Void> chain = Effect.succeed(null);
            for (final var scenario : group) chain = chain.flatMap(ignored -> scenario(scenario));
            return chain.ensuring(() -> busy.remove(subject));
        });
    }

    private Effect<@Nullable Void> scenario(final Scenario scenario) {
        return Effect.defer(() -> {
            launched.add(scenario);
            if (!scenario.impact().isAtMost(options.maxImpact())) {
                deliver(scenario, ScenarioRun.skipped(scenario, scenario.impact() == Impact.MUTATING
                        ? "changes real data and only runs on explicit request"
                        : "its impact " + scenario.impact() + " exceeds what this run allows"));
                return Effect.succeed(null);
            }
            if (System.nanoTime() - deadlineAt >= 0) {
                deadlineReached.set(true);
                deliver(scenario, notStarted(scenario));
                return Effect.succeed(null);
            }
            final var launch = new Launch(scenario, new ScenarioRun(scenario, options, deadlineAt));
            return Effect.<@Nullable Void>callback(resume -> {
                launch.whenDone(() -> resume.accept(Exit.success(null)));
                EffectRuntime.current().async().dispatch(launch::start, launch::rejected);
                return launch::cancel;
            });
        });
    }

    private Report notStarted(final Scenario scenario) {
        return ScenarioRun.of(scenario, Status.TIMED_OUT,
                "not started because the run's deadline of " + Durations.format(options.deadline()) + " was reached");
    }

    private void deliver(final Scenario scenario, final Report report) {
        if (reports.putIfAbsent(scenario, report) == null) publisher.scenario(report);
    }

    private RunReport finish(final Exit<?> exit) {
        if (!exit.isSuccess()) deadlineReached.set(true);
        for (final var scenario : selected) {
            if (!launched.contains(scenario)) {
                deadlineReached.set(true);
                deliver(scenario, notStarted(scenario));
            }
        }
        final var list = selected.stream().map(scenario -> {
            final var report = reports.get(scenario);
            return report != null
                    ? report
                    : ScenarioRun.of(scenario, Status.TIMED_OUT,
                            "did not finish before the run gave up after " + Durations.format(hardLimit())
                                    + "; its report follows when it finishes");
        }).toList();
        if (System.nanoTime() - deadlineAt >= 0) deadlineReached.set(true);
        final var report = new RunReport(
                startedAt, Duration.ofNanos(System.nanoTime() - started), list, deadlineReached.get()
        );
        publisher.finished(report);
        return report;
    }

    /**
     * Starts one scenario in its own fiber and calls {@link #whenDone(Runnable) its callback} once its report was
     * delivered.
     */
    private final class Launch {
        private final Scenario scenario;
        private final ScenarioRun run;
        private @Nullable Runnable done;
        private @Nullable Handle<Report> handle;
        private boolean cancelled;

        private Launch(final Scenario scenario, final ScenarioRun run) {
            this.scenario = scenario;
            this.run = run;
        }

        private void whenDone(final Runnable callback) {
            synchronized (this) {
                done = callback;
            }
        }

        private void start() {
            synchronized (this) {
                if (cancelled) {
                    complete(run.interrupted());
                    return;
                }
            }
            final Handle<Report> started;
            try {
                started = run.effect()
                        .exit()
                        .map(exit -> exit instanceof Exit.Failure<Report>(final var cause)
                                ? run.crashed(cause)
                                : exit.getOrThrow())
                        .runAsync();
            } catch (final Throwable t) {
                complete(run.crashed(Cause.defect(t)));
                return;
            }
            active.put(started, scenario);
            final boolean cancel;
            synchronized (this) {
                handle = started;
                cancel = cancelled;
            }
            started.onExit(exit -> complete(exit instanceof Exit.Success<Report>(final var report)
                    ? report
                    : run.interrupted()));
            if (cancel) started.cancel();
        }

        private void rejected(final Throwable error) {
            complete(run.crashed(Cause.failure(error)));
        }

        private void cancel() {
            final Handle<Report> current;
            synchronized (this) {
                cancelled = true;
                current = handle;
            }
            if (current != null) current.cancel();
        }

        private void complete(final Report report) {
            try {
                deliver(scenario, report);
            } catch (final Throwable t) {
                Publisher.LOGGER.log(Level.ERROR, "Could not deliver the report of " + scenario, t);
            } finally {
                final Runnable callback;
                final Handle<Report> started;
                synchronized (this) {
                    callback = done;
                    started = handle;
                }
                if (started != null) active.remove(started);
                if (callback != null) callback.run();
            }
        }
    }
}
