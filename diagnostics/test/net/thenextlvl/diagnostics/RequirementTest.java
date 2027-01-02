package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.junit.jupiter.api.Test;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequirementTest extends DiagnosticsTestBase {
    @Test
    void unmetRequirementSkipsTheScenario() {
        final var ran = new AtomicBoolean();
        final var cleaned = new AtomicBoolean();
        final var player = Requirement.<String>present("online player", Optional::empty, "no player is online");
        final var report = runOne(Scenario.builder("test", "needs player").selfCleaning()
                .requires(player)
                .step("uses player", scope -> Effect.run(() -> ran.set(true)))
                .cleanup("clean", scope -> Effect.run(() -> cleaned.set(true)))
                .build());
        assertEquals(Status.SKIPPED, report.status());
        assertEquals("requirement 'online player' is not met: no player is online", report.message());
        assertEquals(1, report.steps().size());
        assertEquals(Phase.REQUIREMENT, report.steps().getFirst().phase());
        assertFalse(ran.get());
        assertFalse(cleaned.get());
        assertFalse(report.isProblem());
    }

    @Test
    void requirementValueReachesTheSteps() {
        final var seen = new AtomicReference<String>();
        final var player = Requirement.present("online player", () -> Optional.of("Steve"), "no player is online");
        final var report = runOne(scenario("uses player")
                .requires(player)
                .requires(Requirement.when("server running", () -> true, "the server is stopping"))
                .check("sees player", scope -> seen.set(scope.get(player)))
                .build());
        assertEquals(Status.PASSED, report.status());
        assertEquals("Steve", seen.get());
        assertEquals(Status.PASSED, report.steps().getFirst().status());
    }

    @Test
    void undeclaredRequirementIsAFailure() {
        final var other = Requirement.when("other", () -> true, "never");
        final var report = runOne(scenario("undeclared")
                .check("reads", scope -> scope.get(other))
                .build());
        assertEquals(Status.FAILED, report.status());
        final var message = Objects.requireNonNull(report.message());
        assertTrue(message.contains("does not declare the requirement 'other'"), message);
    }

    @Test
    void throwingRequirementFails() {
        final var broken = Requirement.<String>of("broken", Effect.of(() -> {
            throw new IllegalStateException("cannot tell");
        }));
        final var report = runOne(scenario("broken requirement")
                .requires(broken)
                .step("never", scope -> Effect.succeed(1))
                .build());
        assertEquals(Status.FAILED, report.status());
        assertEquals("requirement 'broken' could not be evaluated: unexpected IllegalStateException: cannot tell",
                report.message());
    }

    @Test
    void hangingRequirementTimesOut() {
        diagnostics.register(scenario("hanging requirement")
                .requires(Requirement.of("hangs", never()))
                .step("never", scope -> Effect.succeed(1))
                .build());
        final var report = run(Selection.all(), RunOptions.defaults().withRequirementDeadline(SHORT))
                .reports()
                .getFirst();
        assertEquals(Status.TIMED_OUT, report.status());
        assertEquals("requirement 'hangs' timed out after 100ms", report.message());
    }

    @Test
    void requirementsAreEvaluatedOnEveryRun() {
        final var online = new AtomicBoolean();
        diagnostics.register(scenario("toggles")
                .requires(Requirement.when("online", online::get, "offline"))
                .step("runs", scope -> Effect.succeed(1))
                .build());
        assertEquals(Status.SKIPPED, runAll().reports().getFirst().status());
        online.set(true);
        assertEquals(Status.PASSED, runAll().reports().getFirst().status());
    }
}
