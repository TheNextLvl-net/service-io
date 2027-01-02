package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrencyTest extends DiagnosticsTestBase {
    private Scenario meeting(final String subject, final CountDownLatch latch) {
        return Scenario.builder(subject, "meet").readOnly()
                .step("wait for the other subject", scope -> Effect.async(() -> {
                    latch.countDown();
                    Expect.that(
                            latch.await(500, TimeUnit.MILLISECONDS), "the other subject did not run at the same time"
                    );
                })).within(Duration.ofSeconds(2))
                .build();
    }

    @Test
    void subjectsRunInParallel() {
        final var latch = new CountDownLatch(2);
        diagnostics.register(meeting("a", latch));
        diagnostics.register(meeting("b", latch));
        final var report = run(Selection.all(), RunOptions.defaults().withParallelism(2));
        assertTrue(report.isHealthy(), TextFormat.format(report));
    }

    @Test
    void parallelismLimitsConcurrentSubjects() {
        final var latch = new CountDownLatch(2);
        diagnostics.register(meeting("a", latch));
        diagnostics.register(meeting("b", latch));
        final var report = run(Selection.all(), RunOptions.defaults().withParallelism(1));
        assertEquals(Status.FAILED, report.reports().getFirst().status());
        assertEquals(Status.PASSED, report.reports().get(1).status());
    }

    @Test
    void scenariosOfOneSubjectRunOneAfterAnother() {
        final var running = new AtomicInteger();
        final var maximum = new AtomicInteger();
        for (var i = 0; i < 5; i++) {
            diagnostics.register(Scenario.builder("shared", "scenario " + i).readOnly()
                    .step("enter",
                            scope -> Effect.run(() -> maximum.accumulateAndGet(running.incrementAndGet(), Math::max)))
                    .step("stay", scope -> Effect.sleep(Duration.ofMillis(20)))
                    .step("leave", scope -> Effect.run(running::decrementAndGet))
                    .build());
        }
        final var report = run(Selection.all(), RunOptions.defaults().withParallelism(8));
        assertTrue(report.isHealthy());
        assertEquals(1, maximum.get());
    }

    @Test
    void mutatingScenariosRunOneAtATimeAcrossSubjects() {
        final var running = new AtomicInteger();
        final var maximum = new AtomicInteger();
        for (var i = 0; i < 4; i++) {
            diagnostics.register(Scenario.builder("subject " + i, "mutating").mutating()
                    .step("enter",
                            scope -> Effect.run(() -> maximum.accumulateAndGet(running.incrementAndGet(), Math::max)))
                    .step("stay", scope -> Effect.sleep(Duration.ofMillis(20)))
                    .step("leave", scope -> Effect.run(running::decrementAndGet))
                    .build());
        }
        final var report = run(
                Selection.all(), RunOptions.defaults().withParallelism(8).withMaxImpact(Impact.MUTATING)
        );
        assertTrue(report.isHealthy(), TextFormat.format(report));
        assertEquals(4, report.reports().size());
        assertEquals(1, maximum.get());
    }

    @Test
    void concurrentRunsDoNotEvaluateTheSameSubjectTwice() {
        final var release = new CountDownLatch(1);
        diagnostics.register(Scenario.builder("shared", "slow").readOnly()
                .step("wait", scope -> Effect.async(() -> release.await(2, TimeUnit.SECONDS)))
                .build());
        final var first = diagnostics.run(Selection.all()).runAsync();
        sleep(100);
        final var second = run(Selection.all(), RunOptions.defaults());
        release.countDown();
        assertEquals(Status.SKIPPED, second.reports().getFirst().status());
        assertEquals("another run is evaluating shared right now", second.reports().getFirst().message());
        assertEquals(Status.PASSED, first.await(WAIT).reports().getFirst().status());
    }

    @Test
    void reportsFollowRegistrationOrder() {
        for (final var subject : new String[]{"c", "a", "b"}) {
            diagnostics.register(Scenario.builder(subject, "x").readOnly()
                    .step("sleep", scope -> Effect.sleep(Duration.ofMillis(subject.equals("c") ? 50 : 0)))
                    .build());
        }
        final var report = runAll();
        assertEquals(List.of("c", "a", "b"), report.reports().stream().map(Report::subject).toList());
    }
}
