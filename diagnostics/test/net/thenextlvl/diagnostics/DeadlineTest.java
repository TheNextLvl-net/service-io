package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeadlineTest extends DiagnosticsTestBase {
    @Test
    void passingScenario() {
        final var report = runOne(scenario("passes")
                .step("one", scope -> Effect.async(() -> 1))
                .check("two", scope -> Expect.that(true, "holds"))
                .build());
        assertEquals(Status.PASSED, report.status());
        assertNull(report.message());
        assertEquals(2, report.steps().size());
        assertTrue(report.steps().stream().allMatch(step -> step.status() == Status.PASSED));
    }

    @Test
    void stepDeadlineTimesOutAndLaterStepsDoNotRun() {
        final var later = new AtomicBoolean();
        final var report = runOne(scenario("hangs")
                .step("first", scope -> Effect.succeed(1))
                .step("hangs", scope -> never()).within(SHORT)
                .step("later", scope -> Effect.run(() -> later.set(true)))
                .build());
        assertEquals(Status.TIMED_OUT, report.status());
        assertEquals("step 'hangs' timed out after 100ms", report.message());
        assertEquals(Status.PASSED, step(report, "first").status());
        assertEquals(Status.TIMED_OUT, step(report, "hangs").status());
        assertEquals("timed out after 100ms", step(report, "hangs").message());
        assertEquals(Status.SKIPPED, step(report, "later").status());
        assertFalse(later.get());
    }

    @Test
    void blockingStepTimesOut() {
        final var report = runOne(scenario("blocks")
                .step("sleeps", scope -> Effect.async(() -> Thread.sleep(2_000))).within(SHORT)
                .build());
        assertEquals(Status.TIMED_OUT, report.status());
        assertTrue(report.duration().compareTo(Duration.ofSeconds(1)) < 0, "took " + report.duration());
    }

    @Test
    void scenarioDeadlineCoversAllSteps() {
        final var third = new AtomicBoolean();
        final var report = runOne(scenario("slow overall")
                .deadline(Duration.ofMillis(150))
                .step("first", scope -> Effect.sleep(Duration.ofMillis(100)))
                .step("second", scope -> Effect.sleep(Duration.ofMillis(100)))
                .step("third", scope -> Effect.run(() -> third.set(true)))
                .build());
        assertEquals(Status.TIMED_OUT, report.status());
        assertEquals(Status.PASSED, step(report, "first").status());
        assertEquals(Status.TIMED_OUT, step(report, "second").status());
        assertEquals("timed out because the scenario took longer than 150ms", step(report, "second").message());
        assertEquals(Status.SKIPPED, step(report, "third").status());
        assertFalse(third.get());
    }

    @Test
    void defaultDeadlines() {
        final var scenario = scenario("defaults")
                .step("a", scope -> Effect.succeed(1))
                .step("b", scope -> Effect.succeed(1)).within(Duration.ofSeconds(5))
                .build();
        assertEquals(Scenario.DEFAULT_STEP_DEADLINE, scenario.steps(Phase.TEST).getFirst().deadline());
        assertEquals(Duration.ofSeconds(35), scenario.deadline());
        final var faster = scenario.toBuilder().stepDeadline(Duration.ofSeconds(1)).build();
        assertEquals(Duration.ofSeconds(6), faster.deadline());
    }

    @Test
    void failingStepStopsTheScenario() {
        final var later = new AtomicBoolean();
        final var report = runOne(scenario("fails")
                .step("checks", scope -> Effect.succeed(5).tap(value -> Expect.equal(10, value, "balance")))
                .step("later", scope -> Effect.run(() -> later.set(true)))
                .build());
        assertEquals(Status.FAILED, report.status());
        assertEquals("step 'checks' failed: balance: expected 10 but was 5", report.message());
        assertEquals("not run because an earlier step did not pass", step(report, "later").message());
        assertFalse(later.get());
    }

    @Test
    void stepsShareState() {
        final Key<Integer> number = Key.of("number");
        final var report = runOne(scenario("state")
                .setup("produce", number, scope -> Effect.async(() -> 21))
                .step("double", scope -> Effect.succeed(scope.get(number) * 2)
                        .tap(value -> scope.note("doubled to " + value))
                        .tap(value -> Expect.equal(42, value, "double")))
                .build());
        assertEquals(Status.PASSED, report.status(), report.message());
        assertEquals(List.of("doubled to 42"), step(report, "double").notes());
    }

    @Test
    void stepThatStoresNothingFails() {
        final Key<String> key = Key.of("value");
        final var report = runOne(scenario("null")
                .step("produce", key, scope -> Effect.<String>succeed(null))
                .build());
        assertEquals(Status.FAILED, report.status());
        assertEquals("produced no value to store under 'value'", step(report, "produce").message());
    }
}
