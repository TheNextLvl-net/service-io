package net.thenextlvl.service.plugin.converter;

import dev.nonswag.effect.Context;
import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectRuntime;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.service.action.ClickAction;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.feature.ClickActions;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.plugin.Fakes;
import net.thenextlvl.service.plugin.MemoryHolograms;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HologramConverterTest {
    private final Plugin plugin = Fakes.plugin("Test", Fakes.server(List.of()));
    private final Location location = new Location(Fakes.world("world"), 1, 2, 3);
    private final MemoryHolograms source = new MemoryHolograms(plugin, false);
    private final MemoryHolograms target = new MemoryHolograms(plugin, true);
    private EffectRuntime runtime;

    @BeforeEach
    void installRuntime() {
        runtime = EffectRuntime.builder().sync(Context.of("sync", Runnable::run, () -> true)).build().install();
    }

    @AfterEach
    void closeRuntime() {
        runtime.close();
    }

    @Test
    void copiesLinesStyleAndPersistence() {
        final var hologram = await(source.createHologram("spawn", location,
                HologramLine.text(Component.text("Hello", NamedTextColor.GOLD)),
                HologramLine.text(Component.text("World"))));
        await(hologram.require(Styling.class).editStyle(style -> style.withScale(3).withShadowed(true)));
        await(hologram.require(Persistence.class).setPersistent(true));
        await(source.createHologram("taken", location));
        await(target.createHologram("taken", location));

        final var report = convert();
        assertEquals(1, report.warnings().size(), "only the existing hologram is worth a warning");
        assertEquals(List.of(), report.failures());

        final var converted = target.getHologram("spawn").orElseThrow();
        assertEquals(location, converted.getLocation());
        assertEquals(hologram.getLines(), converted.getLines());
        assertEquals(hologram.require(Styling.class).getStyle(), converted.require(Styling.class).getStyle());
        assertTrue(converted.require(Persistence.class).isPersistent());
    }

    @Test
    void leavesOutLineSettingsTheTargetDoesNotHave() {
        final var line = HologramLine.text(Component.text("Hello")).withOffset(0, 1, 0).withViewPermission("staff");
        await(source.createHologram("spawn", location, line.withStyle(HologramStyle.DEFAULT.withScale(2))));

        assertEquals(1, convert().warnings().size(), "only the style is worth a warning");
        assertEquals(List.of(line), target.getHologram("spawn").orElseThrow().getLines());
    }

    @Test
    void convertsTheFirstPageOfPagedLinesTheTargetDoesNotHave() {
        final var first = HologramLine.text(Component.text("one"));
        final var other = HologramLine.text(Component.text("two"));
        await(source.createHologram("spawn", location,
                HologramLine.paged(Duration.ofSeconds(1), first, other).withViewPermission("staff"), other));

        final var report = convert();
        assertEquals(1, report.warnings().size(), "only the pages are worth a warning");
        assertEquals(List.of(), report.failures());
        assertEquals(
                List.of(first.withViewPermission("staff"), other), target.getHologram("spawn").orElseThrow().getLines()
        );
    }

    @Test
    void warnsAboutClickActionsTheTargetDoesNotHave() {
        final var hologram = await(
                source.createHologram("spawn", location, HologramLine.text(Component.text("Hello")))
        );
        await(hologram.require(ClickActions.class)
                .setClickActions(0, Map.of(ClickType.LEFT, List.of(new ClickAction.NextPage()))));

        final var warnings = convert().warnings();
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains("click actions"), warnings.getFirst());
        assertEquals(hologram.getLines(), target.getHologram("spawn").orElseThrow().getLines());
    }

    @Test
    void writesNothingIfTheTargetCannotDisplayALine() {
        await(source.createHologram("text", location, HologramLine.text(Component.text("Hello"))));
        await(source.createHologram("pig", location, HologramLine.entity(EntityType.PIG)));
        assertEquals(1, convert().blockers().size());
        assertEquals(List.of(), target.getHolograms());
    }

    private ConversionReport convert() {
        final var converter = new HologramConverter(plugin, source, target);
        await(converter.convert());
        return converter.report();
    }

    private static <T> T await(final Effect<T> effect) {
        return effect.await(Duration.ofSeconds(5));
    }
}
