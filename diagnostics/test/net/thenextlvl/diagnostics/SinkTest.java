package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SinkTest extends DiagnosticsTestBase {
    private void registerMixed() {
        diagnostics.register(Scenario.builder("a", "passes").readOnly().step("ok", scope -> Effect.succeed(1)).build());
        diagnostics.register(Scenario.builder("a", "fails")
                .readOnly()
                .step("bad", scope -> Effect.fail(new Exception("bad")))
                .build());
        diagnostics.register(
                Scenario.builder("b", "times out").readOnly().step("hangs", scope -> never()).within(SHORT).build()
        );
        diagnostics.register(Scenario.builder("b", "skipped").readOnly()
                .requires(Requirement.when("never", () -> false, "not today"))
                .step("ok", scope -> Effect.succeed(1)).build());
    }

    @Test
    void everyReportReachesTheSink() {
        registerMixed();
        final var report = runAll();
        assertEquals(1, sink.started.size());
        assertEquals(4, sink.started.getFirst().size());
        assertEquals(4, sink.reports.size());
        final var received = Set.copyOf(sink.reports);
        assertTrue(received.containsAll(report.reports()));
        assertEquals(List.of(report), sink.finished);
        assertEquals(2, report.problems().size());
        assertTrue(received.containsAll(report.problems()));
        assertTrue(unobserved.isEmpty(), unobserved.toString());
    }

    @Test
    void throwingSinkDoesNotStopOtherSinks() {
        diagnostics.addSink(new ReportSink() {
            @Override
            public void runStarted(final List<Scenario> scenarios) {
                throw new IllegalStateException("broken sink");
            }

            @Override
            public void scenarioFinished(final Report report) {
                throw new IllegalStateException("broken sink");
            }

            @Override
            public void runFinished(final RunReport report) {
                throw new IllegalStateException("broken sink");
            }
        });
        final List<Report> late = new CopyOnWriteArrayList<>();
        diagnostics.addSink(late::add);
        registerMixed();
        final var report = runAll();
        assertEquals(4, report.reports().size());
        assertEquals(4, sink.reports.size());
        assertEquals(4, late.size());
        assertEquals(1, sink.finished.size());
    }

    @Test
    void runSinkReceivesOnlyItsRun() {
        registerMixed();
        final var extra = new RecordingSink();
        diagnostics.run(Selection.subject("a"), RunOptions.defaults(), extra).await(WAIT);
        runAll();
        assertEquals(2, extra.reports.size());
        assertEquals(1, extra.finished.size());
        assertEquals(6, sink.reports.size());
    }

    @Test
    void removedSinkReceivesNothing() {
        registerMixed();
        final var other = new RecordingSink();
        diagnostics.addSink(other).unregister();
        runAll();
        assertTrue(other.reports.isEmpty());
    }
}
