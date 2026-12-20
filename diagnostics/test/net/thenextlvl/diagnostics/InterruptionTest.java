package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InterruptionTest extends DiagnosticsTestBase {
    @Test
    void cancelledRunStillCleansUpAndReports() {
        final var cleaned = new AtomicBoolean();
        diagnostics.register(Scenario.builder("s", "hangs").selfCleaning()
                .step("hangs", scope -> never()).within(Duration.ofSeconds(30))
                .cleanup("clean", scope -> Effect.async(() -> cleaned.set(true)))
                .build());
        final var handle = diagnostics.run(Selection.all()).runAsync();
        sleep(100);
        handle.cancel();
        for (var i = 0; i < 50 && sink.reports.isEmpty(); i++) sleep(20);
        assertTrue(cleaned.get());
        assertEquals(1, sink.reports.size());
        final var report = sink.reports.getFirst();
        assertEquals(Status.FAILED, report.status());
        assertEquals("step 'hangs' was interrupted before it finished", report.message());
        assertEquals(Status.PASSED, step(report, "clean").status());
    }

    @Test
    void closedRuntimeMakesCleanupFailVisible() {
        diagnostics.register(Scenario.builder("s", "hangs").selfCleaning()
                .step("hangs", scope -> never()).within(Duration.ofSeconds(30))
                .cleanup("clean", scope -> Effect.async(() -> 1))
                .build());
        diagnostics.run(Selection.all()).runAsync();
        sleep(100);
        runtime.close();
        for (var i = 0; i < 50 && sink.reports.isEmpty(); i++) sleep(20);
        assertEquals(1, sink.reports.size());
        final var report = sink.reports.getFirst();
        assertEquals(Status.CLEANUP_FAILED, report.status(), TextFormat.format(report));
    }
}
