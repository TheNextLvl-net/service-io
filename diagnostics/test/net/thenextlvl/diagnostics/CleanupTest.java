package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CleanupTest extends DiagnosticsTestBase {
    private static final Key<String> RESOURCE = Key.of("resource");

    @Test
    void cleanupRunsAfterFailure() {
        final var cleaned = new AtomicBoolean();
        final var report = runOne(Scenario.builder("test", "fails").selfCleaning()
                .setup("create", RESOURCE, scope -> Effect.succeed("r1"))
                .step("fails", scope -> Effect.fail(new Exception("broken")))
                .cleanup("remove", RESOURCE, value -> Effect.run(() -> cleaned.set(value.equals("r1"))))
                .build());
        assertEquals(Status.FAILED, report.status());
        assertTrue(cleaned.get());
        assertEquals(Status.PASSED, step(report, "remove").status());
    }

    @Test
    void cleanupRunsAfterTimeout() {
        final var cleaned = new AtomicBoolean();
        final var report = runOne(Scenario.builder("test", "times out").selfCleaning()
                .setup("create", RESOURCE, scope -> Effect.succeed("r1"))
                .step("hangs", scope -> never()).within(SHORT)
                .cleanup("remove", RESOURCE, value -> Effect.run(() -> cleaned.set(true)))
                .build());
        assertEquals(Status.TIMED_OUT, report.status());
        assertTrue(cleaned.get());
    }

    @Test
    void cleanupRunsAfterScenarioTimeout() {
        final var cleaned = new AtomicBoolean();
        final var report = runOne(Scenario.builder("test", "slow").selfCleaning()
                .deadline(SHORT)
                .setup("create", RESOURCE, scope -> Effect.succeed("r1"))
                .step("hangs", scope -> never())
                .cleanup("remove", RESOURCE, value -> Effect.run(() -> cleaned.set(true)))
                .build());
        assertEquals(Status.TIMED_OUT, report.status());
        assertTrue(cleaned.get());
    }

    @Test
    void cleanupFailureIsReported() {
        final var report = runOne(Scenario.builder("test", "leaks").selfCleaning()
                .setup("create", RESOURCE, scope -> Effect.succeed("r1"))
                .step("passes", scope -> Effect.succeed(1))
                .cleanup("remove", RESOURCE, value -> Effect.fail(new Exception("cannot delete " + value)))
                .build());
        assertEquals(Status.CLEANUP_FAILED, report.status());
        assertEquals(
                "cleanup step 'remove' failed: cannot delete r1; state may have been left behind", report.message()
        );
        assertEquals(Status.FAILED, step(report, "remove").status());
        assertTrue(sink.reports.contains(report));
    }

    @Test
    void cleanupFailureKeepsTheTestFailure() {
        final var report = runOne(Scenario.builder("test", "both").selfCleaning()
                .step("fails", scope -> Effect.fail(new Exception("broken")))
                .cleanup("remove", scope -> Effect.fail(new Exception("cannot delete")))
                .build());
        assertEquals(Status.CLEANUP_FAILED, report.status());
        assertEquals("step 'fails' failed: broken; cleanup step 'remove' failed: cannot delete; state may have been left behind",
                report.message());
    }

    @Test
    void cleanupTimeoutIsReported() {
        final var report = runOne(Scenario.builder("test", "slow cleanup").selfCleaning()
                .step("passes", scope -> Effect.succeed(1))
                .cleanup("hangs", scope -> never()).within(SHORT)
                .build());
        assertEquals(Status.CLEANUP_FAILED, report.status());
        assertEquals(Status.TIMED_OUT, step(report, "hangs").status());
    }

    @Test
    void cleanupDeadlineCoversAllCleanupSteps() {
        final var report = runOne(Scenario.builder("test", "slow cleanups").selfCleaning()
                .cleanupDeadline(Duration.ofMillis(150))
                .step("passes", scope -> Effect.succeed(1))
                .cleanup("first", scope -> Effect.sleep(Duration.ofMillis(100)))
                .cleanup("second", scope -> Effect.sleep(Duration.ofMillis(100)))
                .cleanup("third", scope -> Effect.succeed(1))
                .build());
        assertEquals(Status.CLEANUP_FAILED, report.status());
        assertEquals(Status.PASSED, step(report, "first").status());
        assertEquals(Status.TIMED_OUT, step(report, "second").status());
        assertEquals(Status.SKIPPED, step(report, "third").status());
        assertEquals("not run because the cleanup did not finish", step(report, "third").message());
    }

    @Test
    void everyCleanupStepRunsEvenIfOneFails() {
        final List<String> ran = new CopyOnWriteArrayList<>();
        final var report = runOne(Scenario.builder("test", "partial").selfCleaning()
                .step("passes", scope -> Effect.succeed(1))
                .cleanup("first", scope -> Effect.run(() -> {
                    ran.add("first");
                    throw new IllegalStateException("oops");
                }))
                .cleanup("second", scope -> Effect.run(() -> ran.add("second")))
                .build());
        assertEquals(Status.CLEANUP_FAILED, report.status());
        assertEquals(List.of("first", "second"), ran);
        assertEquals("unexpected IllegalStateException: oops", step(report, "first").message());
    }

    @Test
    void keyedCleanupIsSkippedWhenNothingWasCreated() {
        final var cleaned = new AtomicBoolean();
        final var report = runOne(Scenario.builder("test", "nothing created").selfCleaning()
                .setup("create", RESOURCE, scope -> Effect.fail(new Exception("refused")))
                .cleanup("remove", RESOURCE, value -> Effect.run(() -> cleaned.set(true)))
                .build());
        assertEquals(Status.FAILED, report.status());
        assertEquals(Status.SKIPPED, step(report, "remove").status());
        assertEquals("nothing to clean up: 'resource' was never stored", step(report, "remove").message());
        assertFalse(cleaned.get());
    }
}
