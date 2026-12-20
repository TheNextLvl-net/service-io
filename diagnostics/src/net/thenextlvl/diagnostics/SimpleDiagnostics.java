package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.EffectException;
import net.thenextlvl.effect.Handle;
import org.jspecify.annotations.Nullable;

import java.lang.System.Logger.Level;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The default {@link Diagnostics}.
 */
final class SimpleDiagnostics implements Diagnostics {
    private final List<Scenario> scenarios = new ArrayList<>();
    private final List<ReportSink> sinks = new CopyOnWriteArrayList<>();
    private final Set<String> busy = ConcurrentHashMap.newKeySet();
    private final Map<Handle<Report>, Scenario> active = new ConcurrentHashMap<>();

    @Override
    public Registration register(final Scenario scenario) {
        Objects.requireNonNull(scenario, "scenario");
        synchronized (scenarios) {
            for (final var registered : scenarios) {
                if (registered.subject().equals(scenario.subject()) && registered.name().equals(scenario.name())) {
                    throw new IllegalArgumentException("A scenario named '" + scenario.name()
                            + "' is already registered for " + scenario.subject());
                }
            }
            scenarios.add(scenario);
        }
        return () -> unregister(scenario);
    }

    @Override
    public boolean unregister(final Scenario scenario) {
        synchronized (scenarios) {
            return scenarios.removeIf(registered -> registered == scenario);
        }
    }

    @Override
    public int unregisterSubject(final String subject) {
        Objects.requireNonNull(subject, "subject");
        synchronized (scenarios) {
            final var before = scenarios.size();
            scenarios.removeIf(scenario -> scenario.subject().equals(subject));
            return before - scenarios.size();
        }
    }

    @Override
    public List<Scenario> scenarios() {
        synchronized (scenarios) {
            return List.copyOf(scenarios);
        }
    }

    @Override
    public List<Scenario> scenarios(final Selection selection) {
        Objects.requireNonNull(selection, "selection");
        final var selected = new ArrayList<Scenario>();
        for (final var scenario : scenarios()) {
            try {
                if (selection.includes(scenario)) selected.add(scenario);
            } catch (final Throwable t) {
                Publisher.LOGGER.log(Level.ERROR, "A diagnostics selection failed for " + scenario + "; it is left out", t);
            }
        }
        return List.copyOf(selected);
    }

    @Override
    public Set<String> subjects() {
        final var subjects = new LinkedHashSet<String>();
        for (final var scenario : scenarios()) subjects.add(scenario.subject());
        return Collections.unmodifiableSet(subjects);
    }

    @Override
    public Registration addSink(final ReportSink sink) {
        Objects.requireNonNull(sink, "sink");
        sinks.add(sink);
        return () -> sinks.remove(sink);
    }

    @Override
    public Effect<RunReport> run(final Selection selection) {
        return run(selection, RunOptions.defaults());
    }

    @Override
    public Effect<RunReport> run(final Selection selection, final RunOptions options) {
        return start(selection, options, null);
    }

    @Override
    public Effect<RunReport> run(final Selection selection, final RunOptions options, final ReportSink sink) {
        return start(selection, options, Objects.requireNonNull(sink, "sink"));
    }

    private Effect<RunReport> start(final Selection selection, final RunOptions options, @Nullable final ReportSink extra) {
        Objects.requireNonNull(selection, "selection");
        Objects.requireNonNull(options, "options");
        return Effect.defer(() -> {
            final var targets = new ArrayList<>(sinks);
            if (extra != null) targets.add(extra);
            return new DiagnosticRun(scenarios(selection), options, new Publisher(targets), busy, active).effect();
        });
    }

    @Override
    public Effect<@Nullable Void> schedule(final Schedule schedule) {
        Objects.requireNonNull(schedule, "schedule");
        final var options = schedule.options().maxImpact().isBackgroundSafe()
                ? schedule.options()
                : schedule.options().withMaxImpact(Impact.SELF_CLEANING);
        final Effect<@Nullable Void> once = run(Selection.backgroundSafe(), options).map(ignored -> null);
        final var interval = schedule.interval();
        final var runs = interval == null ? once : repeat(once, interval);
        return schedule.delay().isZero() ? runs : Effect.sleep(schedule.delay()).andThen(runs);
    }

    @Override
    public List<Scenario> running() {
        return List.copyOf(active.values());
    }

    @Override
    public List<Scenario> awaitIdle(final Duration timeout) {
        Objects.requireNonNull(timeout, "timeout");
        final var deadline = System.nanoTime() + Durations.nanos(timeout);
        while (true) {
            final var handles = List.copyOf(active.keySet());
            if (handles.isEmpty()) return List.of();
            for (final var handle : handles) {
                final var remaining = deadline - System.nanoTime();
                if (remaining <= 0 || Thread.currentThread().isInterrupted()) return running();
                if (handle.isDone()) {
                    Thread.onSpinWait();
                    continue;
                }
                try {
                    handle.await(Duration.ofNanos(remaining));
                } catch (final EffectException ignored) {
                    if (Thread.currentThread().isInterrupted()) return running();
                }
            }
        }
    }

    private static Effect<@Nullable Void> repeat(final Effect<@Nullable Void> once, final Duration interval) {
        return once.andThen(Effect.sleep(interval)).andThen(Effect.defer(() -> repeat(once, interval)));
    }
}
