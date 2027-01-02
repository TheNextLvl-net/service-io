package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Cause;
import dev.nonswag.effect.Context;
import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectRuntime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

abstract class DiagnosticsTestBase {
    static final Duration WAIT = Duration.ofSeconds(10);
    static final Duration SHORT = Duration.ofMillis(100);

    final List<Cause> unobserved = new CopyOnWriteArrayList<>();
    final RecordingSink sink = new RecordingSink();
    ExecutorService syncExecutor;
    ExecutorService asyncExecutor;
    EffectRuntime runtime;
    Diagnostics diagnostics;

    @BeforeEach
    void installRuntime() {
        syncExecutor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "fake-sync"));
        final var counter = new AtomicInteger();
        asyncExecutor = Executors.newFixedThreadPool(
                16, runnable -> new Thread(runnable, "fake-async-" + counter.incrementAndGet())
        );
        final var sync = Context.of("sync", syncExecutor, () -> thread().equals("fake-sync"));
        final var async = Context.of("async", asyncExecutor, () -> thread().startsWith("fake-async-"));
        runtime = EffectRuntime.builder().sync(sync).async(async).reporter(unobserved::add).build().install();
        diagnostics = Diagnostics.create();
        diagnostics.addSink(sink);
    }

    @AfterEach
    void closeRuntime() throws InterruptedException {
        runtime.close();
        syncExecutor.shutdownNow();
        asyncExecutor.shutdownNow();
        syncExecutor.awaitTermination(5, TimeUnit.SECONDS);
        asyncExecutor.awaitTermination(5, TimeUnit.SECONDS);
    }

    static String thread() {
        return Thread.currentThread().getName();
    }

    RunReport run(final Selection selection, final RunOptions options) {
        return diagnostics.run(selection, options).await(WAIT);
    }

    RunReport runAll() {
        return run(Selection.all(), RunOptions.defaults());
    }

    Report runOne(final Scenario scenario) {
        diagnostics.register(scenario);
        final var report = run(
                Selection.scenario(scenario.subject(), scenario.name()), RunOptions.defaults().allowMutating()
        );
        assertEquals(1, report.reports().size());
        return report.reports().getFirst();
    }

    static Scenario.Builder scenario(final String name) {
        return Scenario.builder("test", name).readOnly();
    }

    static <T> Effect<T> never() {
        return Effect.fromFuture(CompletableFuture::new);
    }

    static StepResult step(final Report report, final String name) {
        return report.steps().stream().filter(step -> step.name().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("No step " + name + " in " + report));
    }

    static void sleep(final long millis) {
        try {
            Thread.sleep(millis);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static final class RecordingSink implements ReportSink {
        final List<List<Scenario>> started = new CopyOnWriteArrayList<>();
        final List<Report> reports = new CopyOnWriteArrayList<>();
        final List<RunReport> finished = new CopyOnWriteArrayList<>();

        @Override
        public void runStarted(final List<Scenario> scenarios) {
            started.add(scenarios);
        }

        @Override
        public void scenarioFinished(final Report report) {
            reports.add(report);
        }

        @Override
        public void runFinished(final RunReport report) {
            finished.add(report);
        }
    }
}
