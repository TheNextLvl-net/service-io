package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.Impact;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiagnosticsSettingsTest {
    private final List<String> invalid = new ArrayList<>();

    private DiagnosticsSettings read(final Map<String, String> values) {
        return DiagnosticsSettings.read(name -> values.get(name.substring(DiagnosticsSettings.PREFIX.length())), invalid::add);
    }

    @Test
    void usesTheDefaultsWithoutProperties() {
        final var settings = read(Map.of());
        assertEquals(DiagnosticsSettings.DEFAULTS, settings);
        assertEquals(new DiagnosticsSettings(true, Duration.ofSeconds(30), Duration.ofMinutes(30), Duration.ofMinutes(5), 4), settings);
        assertTrue(invalid.isEmpty());
    }

    @Test
    void readsEveryProperty() {
        final var settings = read(Map.of(
                "enabled", "FALSE",
                "delay", "0",
                "interval", "1h",
                "deadline", "PT90S",
                "parallelism", "2"
        ));
        assertEquals(new DiagnosticsSettings(false, Duration.ZERO, Duration.ofHours(1), Duration.ofSeconds(90), 2), settings);
        assertTrue(invalid.isEmpty());
    }

    @Test
    void acceptsSecondsAndUnits() {
        assertEquals(Duration.ofSeconds(45), read(Map.of("delay", "45")).delay());
        assertEquals(Duration.ofMillis(500), read(Map.of("delay", "500ms")).delay());
        assertEquals(Duration.ofSeconds(10), read(Map.of("delay", "10s")).delay());
        assertEquals(Duration.ofMinutes(15), read(Map.of("interval", "15m")).interval());
        assertEquals(Duration.ofDays(1), read(Map.of("interval", "1d")).interval());
    }

    @Test
    void replacesInvalidValuesWithTheDefaultAndSaysSo() {
        final var settings = read(Map.of(
                "enabled", "maybe",
                "delay", "-5",
                "interval", "0",
                "deadline", "soon",
                "parallelism", "0"
        ));
        assertEquals(DiagnosticsSettings.DEFAULTS, settings);
        assertEquals(5, invalid.size());
        assertTrue(invalid.getFirst().startsWith("Ignoring serviceio.diagnostics."), invalid.getFirst());
    }

    @Test
    void theScheduleNeverAllowsMutatingScenarios() {
        final var schedule = read(Map.of("parallelism", "8")).schedule();
        assertEquals(Duration.ofSeconds(30), schedule.delay());
        assertEquals(Duration.ofMinutes(30), schedule.interval());
        assertEquals(8, schedule.options().parallelism());
        assertFalse(schedule.options().maxImpact() == Impact.MUTATING);
    }
}
