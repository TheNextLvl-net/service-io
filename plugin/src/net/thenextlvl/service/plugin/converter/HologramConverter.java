package net.thenextlvl.service.plugin.converter;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.feature.ViewPermission;
import net.thenextlvl.service.feature.Viewers;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.feature.ClickActions;
import net.thenextlvl.service.hologram.feature.Pages;
import net.thenextlvl.service.hologram.feature.PrivateHolograms;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.PagedLine;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import java.util.stream.Stream;

final class HologramConverter extends Converter<HologramController> {
    private final AtomicBoolean savesUnknown = new AtomicBoolean();

    public HologramConverter(final Plugin plugin, final HologramController source, final HologramController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return Effect.sync(this::pending)
                .flatMap(pending -> isolateAll(pending, HologramConverter::describe, this::convert))
                .tap(ignored -> {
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
        holograms.stream()
                .filter(hologram -> !pages(hologram).stream()
                        .allMatch(page -> target.canDisplay(plain(page)) || target.canDisplay(plain(firstPages(page)))))
                .forEach(hologram ->
                        report.block("The target cannot display the lines of " + describe(hologram)));
        return report.isBlocked() ? List.of() : holograms;
    }

    private static List<List<HologramLine>> pages(final Hologram hologram) {
        return hologram.getFeature(Pages.class).map(Pages::getPages).orElseGet(() -> List.of(hologram.getLines()));
    }

    private Effect<?> convert(final Hologram hologram) {
        final var what = describe(hologram);
        final var pages = pages(hologram).stream().map(page -> supported(what, page)).toList();
        return create(hologram, pages.getFirst()).flatMap(created ->
                copyPages(what, pages, created)
                        .andThen(copyStyle(what, hologram, created))
                        .andThen(copyClickActions(what, hologram, pages.size(), created))
                        .andThen(copyViewPermission(what, hologram, created))
                        .andThen(copyViewers(what, hologram, created))
                        .andThen(copyPersistence(what, hologram, created)));
    }

    /**
     * Creates the hologram so that nobody sees it who does not see the one of the source, if the target can do that.
     */
    private Effect<Hologram> create(final Hologram hologram, final List<HologramLine> lines) {
        final var viewers = hologram.getFeature(Viewers.class).filter(feature -> !feature.isVisibleByDefault());
        final var holograms = target.getFeature(PrivateHolograms.class);
        return viewers.isPresent() && holograms.isPresent()
                ? holograms.get().createPrivateHologram(
                        hologram.getName(), hologram.getLocation(), viewers.get().getViewers(), lines
                )
                : target.createHologram(hologram.getName(), hologram.getLocation(), lines);
    }

    private static HologramLine withSettings(final HologramLine line, final UnaryOperator<LineSettings> change) {
        final var settings = change.apply(line.settings());
        return line instanceof final PagedLine paged
                ? new PagedLine(paged.pages().stream().map(page -> withSettings(page, change)).toList(),
                        paged.interval(), settings)
                : line.withSettings(settings);
    }

    private static List<HologramLine> withSettings(
            final List<HologramLine> lines, final UnaryOperator<LineSettings> change
    ) {
        return lines.stream().map(line -> withSettings(line, change)).toList();
    }

    private static List<HologramLine> plain(final List<HologramLine> lines) {
        return withSettings(lines, ignored -> LineSettings.DEFAULT);
    }

    private static List<HologramLine> firstPages(final List<HologramLine> lines) {
        return lines.stream().map(line -> line instanceof final PagedLine paged ? paged.page(0) : line).toList();
    }

    /**
     * Leaves out the pages and settings of the lines which the target does not have.
     */
    private List<HologramLine> supported(final String what, final List<HologramLine> source) {
        if (target.canDisplay(source)) return source;
        final var paged = target.canDisplay(plain(source));
        if (!paged)
            report.warn(what + ": only the first page of paged lines was converted, the target has no such lines");
        final var lines = paged ? source : firstPages(source);
        if (target.canDisplay(lines)) return lines;
        final var offset = supports(
                what, "offset", lines, settings -> LineSettings.DEFAULT.withOffset(settings.offset())
        );
        final var style = supports(what, "style", lines, settings -> LineSettings.DEFAULT.withStyle(settings.style()));
        final var permission = supports(what, "view permission", lines,
                settings -> LineSettings.DEFAULT.withViewPermission(settings.viewPermission()));
        return withSettings(lines, settings -> new LineSettings(
                offset ? settings.offset() : LineSettings.DEFAULT.offset(),
                style ? settings.style() : null,
                permission ? settings.viewPermission() : null
        ));
    }

    private boolean supports(
            final String what, final String name, final List<HologramLine> lines,
            final UnaryOperator<LineSettings> setting
    ) {
        if (target.canDisplay(withSettings(lines, setting))) return true;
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
        return lines.stream()
                .flatMap(line -> line instanceof final TextLine text ? text.split().stream() : Stream.of(line))
                .toList();
    }

    private Effect<?> copyStyle(final String what, final Hologram hologram, final Hologram created) {
        final var style = hologram.getFeature(Styling.class).map(Styling::getStyle).orElse(HologramStyle.DEFAULT);
        if (style.equals(HologramStyle.DEFAULT)) return Effect.succeed(true);
        return ifPresent(created, Styling.class, what + ": the style was not converted, the target has none",
                target -> target.editStyle(ignored -> style)
                        .tap(ignored -> report.expectEqual(style, target.getStyle(), what + ": style")));
    }

    private Effect<?> copyClickActions(
            final String what, final Hologram hologram, final int pages, final Hologram created
    ) {
        final var actions = hologram.getFeature(ClickActions.class)
                .map(source -> IntStream.range(0, pages)
                        .mapToObj(source::getClickActions).toList())
                .orElseGet(List::of);
        if (actions.stream().allMatch(Map::isEmpty)) return Effect.succeed(true);
        return ifPresent(created, ClickActions.class,
                what + ": the click actions were not converted, the target has none", target -> {
                    Effect<?> copy = Effect.succeed(true);
                    final var copied = created.hasFeature(Pages.class) ? actions.size() : 1;
                    for (var index = 0; index < copied; index++) {
                        final var page = index;
                        copy = copy.andThen(target.setClickActions(page, actions.get(page)))
                                .tap(ignored -> report.expectEqual(
                                        actions.get(page), target.getClickActions(page), what + ": click actions"
                                ));
                    }
                    return copy.map(ignored -> true).recover(UnsupportedOperationException.class, e -> {
                        report.warn(what + ": not all click actions were converted: " + e.getMessage());
                        return true;
                    });
                });
    }

    private Effect<?> copyViewPermission(final String what, final Hologram hologram, final Hologram created) {
        final var permission = hologram.getFeature(ViewPermission.class).flatMap(ViewPermission::getViewPermission);
        if (permission.isEmpty()) return Effect.succeed(true);
        return ifPresent(created, ViewPermission.class,
                what + ": everyone can see it, the target has no view permission",
                target -> target.setViewPermission(permission.get())
                        .tap(ignored -> report.expectEqual(
                                permission, target.getViewPermission(), what + ": view permission"
                        )));
    }

    private Effect<?> copyViewers(final String what, final Hologram hologram, final Hologram created) {
        final var viewers = hologram.getFeature(Viewers.class).orElse(null);
        if (viewers == null || viewers.isVisibleByDefault()) return Effect.succeed(true);
        final var players = viewers.getViewers();
        return ifPresent(created, Viewers.class, what + ": everyone can see it, the target cannot hide it",
                target -> target.setVisibleByDefault(false)
                        .andThen(Effect.all(players.stream().map(target::addViewer).toList()))
                        .tap(ignored -> {
                            report.expectEqual(false, target.isVisibleByDefault(), what + ": default visibility");
                            report.expect(
                                    target.getViewers().containsAll(players), what + ": not all viewers were copied"
                            );
                        }));
    }

    private Effect<?> copyPersistence(final String what, final Hologram hologram, final Hologram created) {
        final var persistent = hologram.getFeature(Persistence.class).map(Persistence::isPersistent).orElse(true);
        return created.getFeature(Persistence.class)
                .<Effect<?>>map(target -> target.setPersistent(persistent)
                        .tap(ignored -> report.expectEqual(persistent, target.isPersistent(), what + ": persistence")))
                .orElseGet(() -> Effect.run(() -> savesUnknown.set(true)));
    }

    private <T extends Feature> Effect<?> ifPresent(
            final Hologram created, final Class<T> feature, final String missing, final Function<T, Effect<?>> copy
    ) {
        return created.getFeature(feature).map(copy).orElseGet(() -> Effect.run(() -> report.warn(missing)));
    }
}
