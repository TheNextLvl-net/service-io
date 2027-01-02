package net.thenextlvl.service.hologram.line;

import net.kyori.adventure.text.Component;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PagedLineTest {
    private static final Duration SECOND = Duration.ofSeconds(1);
    private static final HologramLine PAGE = HologramLine.text(Component.text("page"));

    @Test
    void pagesWithoutSettingsHaveThoseOfTheLine() {
        final var own = PAGE.withOffset(0, 1, 0);
        final var line = HologramLine.paged(SECOND, PAGE, own)
                .withSettings(LineSettings.DEFAULT.withViewPermission("staff"));
        assertEquals(PAGE.withViewPermission("staff"), line.page(0));
        assertEquals(own, line.page(1));
    }

    @Test
    void refusesWhatCannotBeTurned() {
        final var paged = HologramLine.paged(SECOND, PAGE);
        assertThrows(IllegalArgumentException.class, () -> new PagedLine(List.of(), SECOND));
        assertThrows(IllegalArgumentException.class, () -> HologramLine.paged(SECOND, paged));
        assertThrows(IllegalArgumentException.class, () -> HologramLine.paged(Duration.ZERO, PAGE));
    }
}
