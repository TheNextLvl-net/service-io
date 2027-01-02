package net.thenextlvl.service.plugin;

import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.hologram.action.ClickHandlers;
import net.thenextlvl.service.hologram.action.HologramClick;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClickHandlersTest {
    private final ClickHandlers<String> handlers = new ClickHandlers<>();
    private final List<String> called = new ArrayList<>();
    private final HologramClick click = click();

    @Test
    void keepsOneHandlerForEachPlugin() {
        final var first = plugin("first", new AtomicBoolean(true));
        final var second = plugin("second", new AtomicBoolean(true));
        assertTrue(handlers.set("spawn", first, ignored -> called.add("replaced")));
        assertTrue(handlers.set("spawn", first, ignored -> called.add("first")));
        assertTrue(handlers.set("spawn", second, ignored -> called.add("second")));

        handlers.call("spawn", click);
        handlers.call("other", click);
        assertEquals(List.of("first", "second"), called.stream().sorted().toList());

        assertTrue(handlers.remove("spawn", first));
        assertFalse(handlers.remove("spawn", first));
        assertTrue(handlers.has("spawn"));
        assertTrue(handlers.remove("spawn", second));
        assertTrue(handlers.isEmpty());
    }

    @Test
    void dropsHandlersOfDisabledPlugins() {
        final var enabled = new AtomicBoolean(true);
        handlers.set("spawn", plugin("test", enabled), ignored -> called.add("test"));
        assertTrue(handlers.has("spawn"));

        enabled.set(false);
        handlers.call("spawn", click);
        assertEquals(List.of(), called);
        assertFalse(handlers.has("spawn"));
        assertTrue(handlers.isEmpty());
    }

    @Test
    void logsAHandlerThatFailsAndCallsTheOthers() {
        final var logged = new ArrayList<LogRecord>();
        final var logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(final LogRecord record) {
                logged.add(record);
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        for (final var name : List.of("a", "b"))
            handlers.set("spawn", plugin(name, new AtomicBoolean(true), logger), ignored -> {
                called.add(name);
                throw new IllegalStateException(name);
            });

        handlers.call("spawn", click);
        assertEquals(List.of("a", "b"), called.stream().sorted().toList());
        assertEquals(2, logged.size());
    }

    private static HologramClick click() {
        final var hologram = MemoryHolograms.hologram("spawn", new Location(Fakes.world("world"), 0, 0, 0));
        return new HologramClick(hologram, Fakes.fake(Player.class, "player", Map.of()), ClickType.LEFT, 0, null);
    }

    private static Plugin plugin(final String name, final AtomicBoolean enabled) {
        return plugin(name, enabled, Logger.getLogger(name));
    }

    private static Plugin plugin(final String name, final AtomicBoolean enabled, final Logger logger) {
        return Fakes.fake(
                Plugin.class, name, Map.of("isEnabled", arguments -> enabled.get(), "getLogger", arguments -> logger)
        );
    }
}
