package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextFormatTest extends DiagnosticsTestBase {
    @Test
    void formatsAFailedScenario() {
        final var report = runOne(Scenario.builder("economy: Fake", "lifecycle").selfCleaning()
                .setup("create", scope -> Effect.succeed(1))
                .step("deposit", scope -> Effect.fail(new Exception("insufficient funds")))
                .step("withdraw", scope -> Effect.succeed(1))
                .cleanup("delete", scope -> Effect.run(() -> scope.note("deleted")))
                .build());
        final var lines = TextFormat.format(report).split("\n");
        assertTrue(lines[0].startsWith("[FAILED] economy: Fake / lifecycle ("), lines[0]);
        assertTrue(lines[0].endsWith("): step 'deposit' failed: insufficient funds"), lines[0]);
        assertTrue(lines[1].matches("  passed {5}setup {4}create \\(\\d+ms\\)"), lines[1]);
        assertTrue(lines[2].matches("  failed {5}step {5}deposit \\(\\d+ms\\): insufficient funds"), lines[2]);
        assertEquals("  skipped    step     withdraw: not run because an earlier step did not pass", lines[3]);
        assertTrue(lines[4].startsWith("  passed     cleanup  delete ("), lines[4]);
        assertEquals("      deleted", lines[5]);
    }

    @Test
    void summarizesARun() {
        diagnostics.register(scenario("a").step("ok", scope -> Effect.succeed(1)).build());
        diagnostics.register(scenario("b").step("bad", scope -> Effect.fail(new Exception("bad"))).build());
        final var report = runAll();
        final var summary = TextFormat.summary(report);
        assertTrue(summary.startsWith("Diagnostics finished in "), summary);
        assertTrue(summary.endsWith(": 2 scenarios, 1 passed, 1 failed"), summary);
        final var text = TextFormat.format(report);
        assertTrue(text.contains("[PASSED] test / a"), text);
        assertTrue(text.contains("\n  failed     step     bad"), text);
    }

    @Test
    void formatsDurations() {
        assertEquals("250ms", Durations.format(Duration.ofMillis(250)));
        assertEquals("1.5s", Durations.format(Duration.ofMillis(1_500)));
        assertEquals("30s", Durations.format(Duration.ofSeconds(30)));
        assertEquals("2m 30s", Durations.format(Duration.ofSeconds(150)));
        assertEquals("5m", Durations.format(Duration.ofMinutes(5)));
        assertEquals("1h 30m", Durations.format(Duration.ofMinutes(90)));
    }
}
