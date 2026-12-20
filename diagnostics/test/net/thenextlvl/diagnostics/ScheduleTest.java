package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScheduleTest extends DiagnosticsTestBase {
    @Test
    void runsOnceAfterTheDelay() {
        final var runs = new AtomicInteger();
        diagnostics.register(scenario("count").step("count", scope -> Effect.run(runs::incrementAndGet)).build());
        final var started = System.nanoTime();
        diagnostics.schedule(Schedule.after(Duration.ofMillis(100))).await(WAIT);
        assertTrue(System.nanoTime() - started >= Duration.ofMillis(100).toNanos());
        assertEquals(1, runs.get());
        assertEquals(1, sink.finished.size());
    }

    @Test
    void repeatsUntilCancelledAndNeverRunsMutatingScenarios() {
        final var runs = new AtomicInteger();
        final var mutations = new AtomicInteger();
        diagnostics.register(scenario("count").step("count", scope -> Effect.run(runs::incrementAndGet)).build());
        diagnostics.register(Scenario.builder("test", "mutate").mutating()
                .step("mutate", scope -> Effect.run(mutations::incrementAndGet)).build());
        final var handle = diagnostics.schedule(Schedule.after(Duration.ZERO).every(Duration.ofMillis(50))
                .withOptions(RunOptions.defaults().allowMutating())).runAsync();
        sleep(400);
        handle.cancel();
        sleep(100);
        final var count = runs.get();
        assertTrue(count >= 3, "ran " + count + " times");
        sleep(200);
        assertEquals(count, runs.get());
        assertEquals(0, mutations.get());
        assertTrue(sink.finished.stream().allMatch(report -> report.reports().size() == 1));
    }

    @Test
    void picksUpScenariosRegisteredLater() {
        final var runs = new AtomicInteger();
        final var handle = diagnostics.schedule(Schedule.after(Duration.ZERO).every(Duration.ofMillis(50))).runAsync();
        sleep(120);
        diagnostics.register(scenario("late").step("count", scope -> Effect.run(runs::incrementAndGet)).build());
        sleep(200);
        handle.cancel();
        assertTrue(runs.get() >= 1);
    }
}
