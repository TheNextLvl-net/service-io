package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AwaitIdleTest extends DiagnosticsTestBase {
    @Test
    void returnsAtOnceWhenNothingRuns() {
        final var started = System.nanoTime();
        assertEquals(List.of(), diagnostics.awaitIdle(WAIT));
        assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(1));
    }

    @Test
    void waitsForTheCleanupOfACancelledRun() throws InterruptedException {
        final var stepStarted = new CountDownLatch(1);
        final var scenario = Scenario.builder("s", "hangs").selfCleaning()
                .step("hangs", scope -> Effect.run(stepStarted::countDown).andThen(never()))
                .cleanup("slow cleanup", scope -> Effect.sleep(Duration.ofMillis(300)))
                .build();
        diagnostics.register(scenario);
        final var handle = diagnostics.run(Selection.all()).runAsync();
        assertTrue(stepStarted.await(5, TimeUnit.SECONDS));
        assertEquals(List.of(scenario), diagnostics.running());
        handle.cancel();
        assertEquals(List.of(), diagnostics.awaitIdle(WAIT));
        assertEquals(List.of(), diagnostics.running());
        assertEquals(1, sink.reports.size());
        assertEquals(Status.PASSED, step(sink.reports.getFirst(), "slow cleanup").status());
    }

    @Test
    void returnsWhatIsStillRunningWhenTheTimeRunsOut() throws InterruptedException {
        final var stepStarted = new CountDownLatch(1);
        final var scenario = Scenario.builder("s", "slow").selfCleaning()
                .step("hangs", scope -> Effect.run(stepStarted::countDown).andThen(never()))
                .cleanup("very slow cleanup", scope -> Effect.sleep(Duration.ofSeconds(2)))
                .build();
        diagnostics.register(scenario);
        final var handle = diagnostics.run(Selection.all()).runAsync();
        assertTrue(stepStarted.await(5, TimeUnit.SECONDS));
        handle.cancel();
        final var started = System.nanoTime();
        assertEquals(List.of(scenario), diagnostics.awaitIdle(Duration.ofMillis(200)));
        assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(1));
    }

    @Test
    void runsCleanupStepsThatNeedTheWaitingThreadOnIt() throws Exception {
        final var stepStarted = new CountDownLatch(1);
        final var cleanedOn = new AtomicReference<String>();
        final var scenario = Scenario.builder("s", "sync cleanup").selfCleaning()
                .step("hangs", scope -> Effect.run(stepStarted::countDown).andThen(never()))
                .cleanup("on the server thread", scope -> Effect.sleep(Duration.ofMillis(100))
                        .andThen(Effect.sync(() -> cleanedOn.set(thread()))))
                .build();
        diagnostics.register(scenario);
        final var handle = diagnostics.run(Selection.all()).runAsync();
        assertTrue(stepStarted.await(5, TimeUnit.SECONDS));
        final var left = syncExecutor.submit(() -> {
            handle.cancel();
            return diagnostics.awaitIdle(Duration.ofSeconds(3));
        }).get(10, TimeUnit.SECONDS);
        assertEquals(List.of(), left);
        assertEquals("fake-sync", cleanedOn.get());
        assertEquals(Status.PASSED, step(sink.reports.getFirst(), "on the server thread").status());
    }
}
