package net.thenextlvl.service.providers.paged;

import net.kyori.adventure.text.Component;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CycleTest {
    private static final HologramLine FIXED = text("fixed");
    private static final HologramLine PAGED = HologramLine.paged(Duration.ofSeconds(1), text("one"), text("two\nlines"));

    @Test
    void turnsPagesAndStartsOver() {
        final var cycle = cycle();
        assertEquals(rows("one", ""), cycle.rowsAt(seconds(0), null));
        assertFalse(cycle.isDue(seconds(0.9)));
        assertTrue(cycle.isDue(seconds(1)));
        assertEquals(rows("two", "lines"), cycle.rowsAt(seconds(1), null));
        assertFalse(cycle.isDue(seconds(1.9)));
        assertEquals(rows("one", ""), cycle.rowsAt(seconds(2), null));
    }

    @Test
    void keepsWhatThePluginMadeOfOtherLines() {
        final var kept = List.of(List.of(text("kept"), text("one"), text(""), text("also kept")));
        assertEquals(List.of(List.of(text("kept"), text("two"), text("lines"), text("also kept"))), cycle().rowsAt(seconds(1), kept));
    }

    @Test
    void matchesAnyPageButNotOtherChanges() {
        final var cycle = cycle();
        cycle.written = cycle.rowsAt(seconds(0), null);
        assertTrue(cycle.matches(rows("one", "")));
        assertTrue(cycle.matches(rows("two", "lines")));
        assertFalse(cycle.matches(List.of(List.of(FIXED, text("one"), text(""), text("changed")))));
        assertFalse(cycle.matches(List.of(List.of(FIXED, text("one"), FIXED))));
        assertFalse(cycle.matches(List.of(List.of(FIXED, text("one"), text(""), FIXED), List.of())));
    }

    private static Cycle cycle() {
        return new Cycle(List.of(List.of(FIXED, PAGED, FIXED)), null, 0);
    }

    private static List<List<HologramLine>> rows(final String first, final String second) {
        return List.of(List.of(FIXED, text(first), text(second), FIXED));
    }

    private static HologramLine text(final String text) {
        return HologramLine.text(Component.text(text));
    }

    private static long seconds(final double seconds) {
        return (long) (seconds * 1.0E9);
    }
}
