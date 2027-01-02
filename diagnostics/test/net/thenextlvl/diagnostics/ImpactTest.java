package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImpactTest extends DiagnosticsTestBase {
    private final AtomicInteger readOnly = new AtomicInteger();
    private final AtomicInteger selfCleaning = new AtomicInteger();
    private final AtomicInteger mutating = new AtomicInteger();

    private void registerAll() {
        diagnostics.register(Scenario.builder("s", "read").readOnly()
                .step("read", scope -> Effect.run(readOnly::incrementAndGet)).build());
        diagnostics.register(Scenario.builder("s", "clean").selfCleaning()
                .step("create", scope -> Effect.run(selfCleaning::incrementAndGet))
                .cleanup("remove", scope -> Effect.succeed(1)).build());
        diagnostics.register(Scenario.builder("s", "mutate").mutating()
                .step("mutate", scope -> Effect.run(mutating::incrementAndGet)).build());
    }

    @Test
    void backgroundSelectionExcludesMutatingScenarios() {
        registerAll();
        final var report = run(Selection.backgroundSafe(), RunOptions.defaults());
        assertEquals(2, report.reports().size());
        assertEquals(2, report.count(Status.PASSED));
        assertEquals(1, readOnly.get());
        assertEquals(1, selfCleaning.get());
        assertEquals(0, mutating.get());
    }

    @Test
    void mutatingScenariosAreSkippedUnlessAllowed() {
        registerAll();
        final var report = runAll();
        assertEquals(3, report.reports().size());
        final var skipped = report.reports().get(2);
        assertEquals(Status.SKIPPED, skipped.status());
        assertEquals("changes real data and only runs on explicit request", skipped.message());
        assertEquals(0, mutating.get());

        final var allowed = run(Selection.scenario("s", "mutate"), RunOptions.defaults().allowMutating());
        assertEquals(Status.PASSED, allowed.reports().getFirst().status());
        assertEquals(1, mutating.get());
    }

    @Test
    void readOnlyLimitSkipsSelfCleaningScenarios() {
        registerAll();
        final var report = run(Selection.backgroundSafe(), RunOptions.defaults().withMaxImpact(Impact.READ_ONLY));
        assertEquals(Status.PASSED, report.reports().getFirst().status());
        assertEquals(Status.SKIPPED, report.reports().get(1).status());
        assertEquals(0, selfCleaning.get());
    }

    @Test
    void impactMustBeDeclared() {
        final var error = assertThrows(IllegalStateException.class, () -> Scenario.builder("s", "undeclared")
                .step("step", scope -> Effect.succeed(1)).build());
        assertEquals("Scenario 'undeclared' must declare its impact: readOnly(), selfCleaning() or mutating()",
                error.getMessage());
    }

    @Test
    void selfCleaningScenarioNeedsCleanup() {
        assertThrows(IllegalStateException.class, () -> Scenario.builder("s", "no cleanup").selfCleaning()
                .step("create", scope -> Effect.succeed(1)).build());
    }

    @Test
    void scenarioNeedsAStep() {
        assertThrows(IllegalStateException.class, () -> Scenario.builder("s", "empty").readOnly()
                .cleanup("only cleanup", scope -> Effect.succeed(1)).build());
        assertThrows(IllegalStateException.class, () -> Scenario.builder("s", "within first").within(SHORT));
        assertThrows(IllegalArgumentException.class, () -> Scenario.builder(" ", "blank"));
    }

    @Test
    void buildersAreImmutable() {
        final var base = Scenario.builder("s", "base").readOnly().step("one", scope -> Effect.succeed(1));
        final var longer = base.step("two", scope -> Effect.succeed(2));
        assertEquals(1, base.build().steps(Phase.TEST).size());
        assertEquals(2, longer.build().steps(Phase.TEST).size());
        assertEquals("other", base.subject("other").build().subject());
        assertEquals("s", base.build().subject());
    }
}
