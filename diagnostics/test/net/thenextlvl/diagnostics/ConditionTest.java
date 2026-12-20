package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConditionTest extends DiagnosticsTestBase {
    @Test
    void skipsAStepWhoseConditionDoesNotHoldAndGoesOn() {
        final var skipped = new AtomicBoolean();
        final var after = new AtomicBoolean();
        final var report = runOne(scenario("capabilities")
                .step("unsupported", scope -> Effect.run(() -> skipped.set(true)))
                .onlyIf(scope -> false, "the provider does not support it")
                .step("supported", scope -> Effect.run(() -> after.set(true)))
                .build());
        assertEquals(Status.PASSED, report.status());
        assertFalse(skipped.get());
        assertTrue(after.get());
        assertEquals(Status.SKIPPED, step(report, "unsupported").status());
        assertEquals("the provider does not support it", step(report, "unsupported").message());
        assertEquals(Status.PASSED, step(report, "supported").status());
    }

    @Test
    void runsAStepWhoseConditionHolds() {
        final var report = runOne(scenario("supported")
                .step("runs", scope -> Effect.succeed(1))
                .onlyIf(scope -> true, "never shown")
                .build());
        assertEquals(Status.PASSED, step(report, "runs").status());
    }

    @Test
    void aConditionThatThrowsFailsTheStep() {
        final var report = runOne(scenario("broken condition")
                .step("checked", scope -> Effect.succeed(1))
                .onlyIf(scope -> {
                    throw new IllegalStateException("cannot tell");
                }, "unused")
                .build());
        assertEquals(Status.FAILED, report.status());
        assertEquals(Status.FAILED, step(report, "checked").status());
    }

    @Test
    void conditionsCanReadTheScope() {
        final var supported = Key.<Boolean>of("supported");
        final var report = runOne(scenario("scope")
                .setup("look", supported, scope -> Effect.succeed(false))
                .step("depends", scope -> Effect.succeed(1))
                .onlyIf(scope -> scope.get(supported), "not supported here")
                .build());
        assertEquals(Status.PASSED, report.status());
        assertEquals(Status.SKIPPED, step(report, "depends").status());
    }

    @Test
    void appliesToTheStepAddedLast() {
        assertThrows(IllegalStateException.class, () -> Scenario.builder("s", "n").onlyIf(scope -> true, "reason"));
    }
}
