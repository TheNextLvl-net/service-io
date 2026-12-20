package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RunDeadlineTest extends DiagnosticsTestBase {
    @Test
    void runDeadlineStopsRunningAndPendingScenarios() {
        final var cleaned = new AtomicBoolean();
        final var startedSecond = new AtomicBoolean();
        diagnostics.register(Scenario.builder("slow", "hangs").selfCleaning()
                .step("hangs", scope -> never()).within(Duration.ofSeconds(30))
                .cleanup("clean", scope -> Effect.run(() -> cleaned.set(true)))
                .build());
        diagnostics.register(Scenario.builder("slow", "after").readOnly()
                .step("runs", scope -> Effect.run(() -> startedSecond.set(true)))
                .build());
        final var started = System.nanoTime();
        final var report = run(Selection.all(), RunOptions.defaults().withDeadline(Duration.ofMillis(200)));
        assertTrue(System.nanoTime() - started < Duration.ofSeconds(2).toNanos());
        assertTrue(report.deadlineReached());

        final var hung = report.reports().getFirst();
        assertEquals(Status.TIMED_OUT, hung.status());
        assertEquals("timed out because the run's deadline of 200ms was reached", step(hung, "hangs").message());
        assertTrue(cleaned.get());

        final var pending = report.reports().get(1);
        assertEquals(Status.TIMED_OUT, pending.status());
        assertEquals("not started because the run's deadline of 200ms was reached", pending.message());
        assertFalse(startedSecond.get());
        assertEquals(2, sink.reports.size());
    }

    @Test
    void runWithinDeadlineIsNotFlagged() {
        diagnostics.register(scenario("quick").step("quick", scope -> Effect.succeed(1)).build());
        final var report = runAll();
        assertFalse(report.deadlineReached());
        assertTrue(report.isHealthy());
    }

    @Test
    void emptyRun() {
        final var report = runAll();
        assertTrue(report.reports().isEmpty());
        assertTrue(report.isHealthy());
        assertEquals(1, sink.finished.size());
    }
}
