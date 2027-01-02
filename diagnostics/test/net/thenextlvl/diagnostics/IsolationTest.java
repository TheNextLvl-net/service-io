package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IsolationTest extends DiagnosticsTestBase {
    private void registerHealthy(final String subject) {
        diagnostics.register(Scenario.builder(subject, "healthy").readOnly()
                .step("works", scope -> Effect.async(() -> 1))
                .build());
    }

    @Test
    void brokenScenariosDoNotAffectOthers() {
        registerHealthy("before");
        diagnostics.register(Scenario.builder("broken", "throws while building").readOnly()
                .step("throws", scope -> {
                    throw new IllegalStateException("no effect for you");
                })
                .build());
        diagnostics.register(Scenario.builder("broken", "returns null").readOnly()
                .step("null", scope -> null)
                .build());
        diagnostics.register(Scenario.builder("broken", "throws inside").readOnly()
                .step("throws", scope -> Effect.async(() -> {
                    throw new OutOfMemoryError("pretend");
                }))
                .build());
        diagnostics.register(Scenario.builder("broken", "is cancelled").readOnly()
                .step("cancelled future", scope -> Effect.fromFuture(
                        () -> CompletableFuture.failedFuture(new CancellationException("gone"))
                ))
                .build());
        diagnostics.register(Scenario.builder("hanging", "hangs").readOnly()
                .step("hangs", scope -> never()).within(Duration.ofMillis(200))
                .build());
        diagnostics.register(Scenario.builder("blocking", "blocks").readOnly()
                .step("blocks", scope -> Effect.of(() -> {
                    Thread.sleep(1_000);
                    return 1;
                })).within(Duration.ofMillis(200))
                .build());
        registerHealthy("after");

        final var report = runAll();
        assertEquals(8, report.reports().size(), TextFormat.format(report));
        assertEquals(Status.PASSED, report.reports().getFirst().status());
        assertEquals("step 'throws' failed: unexpected IllegalStateException: no effect for you",
                report.reports().get(1).message());
        assertEquals("step 'null' failed: unexpected NullPointerException: The step returned no effect",
                report.reports().get(2).message());
        assertEquals(Status.FAILED, report.reports().get(3).status());
        assertEquals(Status.FAILED, report.reports().get(4).status());
        final var message = Objects.requireNonNull(report.reports().get(4).message());
        assertTrue(message.contains("interrupted"), message);
        assertEquals(Status.TIMED_OUT, report.reports().get(5).status());
        assertEquals(Status.TIMED_OUT, report.reports().get(6).status());
        assertEquals(Status.PASSED, report.reports().get(7).status());
        assertEquals(8, sink.reports.size());
    }

    @Test
    void throwingSelectionLeavesTheScenarioOut() {
        registerHealthy("a");
        registerHealthy("b");
        final var report = run(scenario -> {
            if (scenario.subject().equals("a")) throw new IllegalStateException("bad selection");
            return true;
        }, RunOptions.defaults());
        assertEquals(1, report.reports().size());
        assertEquals("b", report.reports().getFirst().subject());
    }
}
