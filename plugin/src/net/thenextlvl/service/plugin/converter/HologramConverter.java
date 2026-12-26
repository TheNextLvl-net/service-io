package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.feature.Pages;
import net.thenextlvl.service.hologram.feature.Persistence;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.feature.ViewPermission;
import net.thenextlvl.service.hologram.feature.Viewers;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Stream;

final class HologramConverter extends Converter<HologramController> {
    private final AtomicBoolean savesUnknown = new AtomicBoolean();

    public HologramConverter(final Plugin plugin, final HologramController source, final HologramController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return Effect.sync(this::pending).flatMap(pending -> isolateAll(pending, HologramConverter::describe, this::convert)).tap(ignored -> {
            if (savesUnknown.get())
                report.warn("The target does not tell whether it saves holograms, check that they are still there after a restart");
        });
    }

    private static String describe(final Hologram hologram) {
        return "hologram '" + hologram.getName() + "'";
    }

    private List<Hologram> pending() {
        final var holograms = source.getHolograms().stream().filter(hologram -> {
            if (target.getHologram(hologram.getName()).isEmpty()) return true;
            report.warn("Hologram '" + hologram.getName() + "' already exists in the target and was not converted");
            return false;
        }).toList();
        holograms.stream().filter(hologram -> !pages(hologram).stream().allMatch(page -> target.canDisplay(plain(page)))).forEach(hologram ->
                report.block("The target cannot display the lines of " + describe(hologram)));
        return report.isBlocked() ? List.of() : holograms;
    }

    private static List<List<HologramLine>> pages(final Hologram hologram) {
        return hologram.getFeature(Pages.class).map(Pages::getPages).orElseGet(() -> List.of(hologram.getLines()));
    }

    private Effect<?> convert(final Hologram hologram) {
        final var what = describe(hologram);
        final var pages = pages(hologram).stream().map(page -> supported(what, page)).toList();
        return target.createHologram(hologram.getName(), hologram.getLocation(), pages.getFirst()).flatMap(created ->
                copyPages(what, pages, created)
                        .andThen(copyStyle(what, hologram, created))
                        .andThen(copyViewPermission(what, hologram, created))
                        .andThen(copyViewers(what, hologram, created))
                        .andThen(copyPersistence(what, hologram, created)));
    }

    private static List<HologramLine> plain(final List<HologramLine> lines) {
        return lines.stream().map(line -> line.withSettings(LineSettings.DEFAULT)).toList();
    }

    /**
     * Leaves out the settings of the lines which the target does not have.
     */
    private List<HologramLine> supported(final String what, final List<HologramLine> lines) {
        if (target.canDisplay(lines)) return lines;
        final var offset = supports(what, "offset", lines, line -> LineSettings.DEFAULT.withOffset(line.settings().offset()));
        final var style = supports(what, "style", lines, line -> LineSettings.DEFAULT.withStyle(line.settings().style()));
        final var permission = supports(what, "view permission", lines, line -> LineSettings.DEFAULT.withViewPermission(line.settings().viewPermission()));
        return lines.stream().map(line -> line.withSettings(new LineSettings(
                offset ? line.settings().offset() : LineSettings.DEFAULT.offset(),
                style ? line.settings().style() : null,
                permission ? line.settings().viewPermission() : null
        ))).toList();
    }

    private boolean supports(final String what, final String name, final List<HologramLine> lines, final Function<HologramLine, LineSettings> setting) {
        if (target.canDisplay(lines.stream().map(line -> line.withSettings(setting.apply(line))).toList())) return true;
        report.warn(what + ": the " + name + " of single lines was not converted, the target has none");
        return false;
    }

    private Effect<?> copyPages(final String what, final List<List<HologramLine>> pages, final Hologram created) {
        if (pages.size() == 1) return expectPages(what, pages, created);
        return ifPresent(created, Pages.class, what + ": only the first page was converted, the target has no pages",
                target -> target.setPages(pages).andThen(expectPages(what, pages, created)));
    }

    private Effect<?> expectPages(final String what, final List<List<HologramLine>> pages, final Hologram created) {
        return Effect.run(() -> {
            final var converted = pages(created).stream().map(HologramConverter::split).toList();
            report.expect(converted.equals(pages.stream().map(HologramConverter::split).toList()),
                    what + ": the target does not show all lines exactly like the source");
        });
    }

    private static List<HologramLine> split(final List<HologramLine> lines) {
        return lines.stream().<HologramLine>flatMap(line -> line instanceof final TextLine text ? text.split().stream() : Stream.of(line)).toList();
    }

    private Effect<?> copyStyle(final String what, final Hologram hologram, final Hologram created) {
        final var style = hologram.getFeature(Styling.class).map(Styling::getStyle).orElse(HologramStyle.DEFAULT);
        if (style.equals(HologramStyle.DEFAULT)) return Effect.succeed(true);
        return ifPresent(created, Styling.class, what + ": the style was not converted, the target has none",
                target -> target.editStyle(ignored -> style)
                        .tap(ignored -> report.expectEqual(style, target.getStyle(), what + ": style")));
    }

    private Effect<?> copyViewPermission(final String what, final Hologram hologram, final Hologram created) {
        final var permission = hologram.getFeature(ViewPermission.class).flatMap(ViewPermission::getViewPermission);
        if (permission.isEmpty()) return Effect.succeed(true);
        return ifPresent(created, ViewPermission.class, what + ": everyone can see it, the target has no view permission",
                target -> target.setViewPermission(permission.get())
                        .tap(ignored -> report.expectEqual(permission, target.getViewPermission(), what + ": view permission")));
    }

    private Effect<?> copyViewers(final String what, final Hologram hologram, final Hologram created) {
        final var viewers = hologram.getFeature(Viewers.class);
        if (viewers.map(Viewers::isVisibleByDefault).orElse(true)) return Effect.succeed(true);
        final var players = viewers.get().getViewers();
        return ifPresent(created, Viewers.class, what + ": everyone can see it, the target cannot hide it",
                target -> target.setVisibleByDefault(false)
                        .andThen(Effect.all(players.stream().map(target::addViewer).toList()))
                        .tap(ignored -> {
                            report.expectEqual(false, target.isVisibleByDefault(), what + ": default visibility");
                            report.expect(target.getViewers().containsAll(players), what + ": not all viewers were copied");
                        }));
    }

    private Effect<?> copyPersistence(final String what, final Hologram hologram, final Hologram created) {
        final var persistent = hologram.getFeature(Persistence.class).map(Persistence::isPersistent).orElse(true);
        return created.getFeature(Persistence.class).<Effect<?>>map(target -> target.setPersistent(persistent)
                .tap(ignored -> report.expectEqual(persistent, target.isPersistent(), what + ": persistence"))
        ).orElseGet(() -> Effect.run(() -> savesUnknown.set(true)));
    }

    private <T extends Feature> Effect<?> ifPresent(
            final Hologram created, final Class<T> feature, final String missing, final Function<T, Effect<?>> copy
    ) {
        return created.getFeature(feature).<Effect<?>>map(copy).orElseGet(() -> Effect.run(() -> report.warn(missing)));
    }
}
