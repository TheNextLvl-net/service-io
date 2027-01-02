package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Requirement;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.Scope;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.action.ClickAction;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.feature.ViewPermission;
import net.thenextlvl.service.feature.Viewers;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.feature.ClickActions;
import net.thenextlvl.service.hologram.feature.Clickable;
import net.thenextlvl.service.hologram.feature.Pages;
import net.thenextlvl.service.hologram.feature.PrivateHolograms;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The scenarios of a {@link HologramController}. Holograms the scenarios create have random names and are deleted
 * again. The background scenarios place their holograms at the bottom of the world below the spawn point, where nobody
 * sees it; the scenario that places one next to a player is {@link net.thenextlvl.diagnostics.Impact#MUTATING
 * mutating} and only runs on request.
 */
final class HologramScenarios {
    private static final Key<String> NAME = Key.of("unused hologram name");
    private static final Key<Hologram> HOLOGRAM = Key.of("hologram");
    private static final Key<Location> LOCATION = Key.of("location");
    private static final HologramLine FIRST = HologramLine.text(Component.text("Hello from ", NamedTextColor.GOLD)
            .append(Component.text("ServiceIO", NamedTextColor.AQUA)));
    private static final HologramLine SECOND = HologramLine.text(Component.text("Second line"));
    private static final HologramLine THIRD = HologramLine.text(Component.text("Third line", NamedTextColor.RED));

    private HologramScenarios() {
    }

    static @Unmodifiable List<Scenario> create(
            final String subject, final HologramController controller, final Players players,
            final Supplier<? extends List<World>> worlds
    ) {
        final var hidden = Checks.hidden(worlds);
        return List.of(holograms(subject, controller), lifecycle(subject, controller, hidden),
                contents(subject, controller, hidden), forPlayer(subject, controller, players));
    }

    private static Scenario holograms(final String subject, final HologramController controller) {
        return Scenario.builder(subject, "holograms")
                .description("Reads every hologram")
                .readOnly()
                .step("read holograms", scope -> Effect.sync(() -> {
                    final var holograms = controller.getHolograms();
                    holograms.forEach(hologram -> Expect.present(controller.getHologram(hologram.getName()),
                            "getHologram('" + hologram.getName() + "')"));
                    scope.note(holograms.size() + " hologram(s) with "
                            + holograms.stream().mapToInt(hologram -> hologram.getLines().size()).sum() + " line(s)");
                    return null;
                }))
                .build();
    }

    private static Scenario lifecycle(
            final String subject, final HologramController controller, final Requirement<Location> hidden
    ) {
        return disposableHologram(
                Scenario.builder(subject, "hologram lifecycle")
                        .description("Creates a disposable hologram where nobody sees it, changes everything about it and deletes it")
                        .selfCleaning()
                        .requires(hidden),
                controller, scope -> Effect.succeed(scope.get(hidden).clone())
        )
                .step("hologram is registered", scope -> Effect.sync(() -> {
                    final var hologram = Expect.present(controller.getHologram(scope.get(NAME)), "getHologram(name)");
                    Expect.equal(scope.get(NAME), hologram.getName(), "getName()");
                    Expect.that(
                            controller.getHolograms().contains(hologram), "getHolograms() does not contain the hologram"
                    );
                    expectAt(scope.get(LOCATION), hologram);
                    return null;
                }))
                .step("name is taken", scope -> Effect.defer(
                                () -> controller.createHologram(scope.get(NAME), scope.get(LOCATION), FIRST)
                        )
                        .map(ignored -> false).recover(IllegalArgumentException.class, taken -> true)
                        .tap(refused -> Expect.that(refused, "a second hologram with the same name was created")))
                .step("lines", scope -> lines(scope.get(HOLOGRAM)))
                .step("teleport", scope -> {
                    final var hologram = scope.get(HOLOGRAM);
                    final var target = scope.get(LOCATION).clone().add(0, 2, 0);
                    return Checks.changes(hologram.teleport(target), "teleport")
                            .tap(ignored -> expectAt(target, hologram))
                            .andThen(Checks.unchanged(hologram.teleport(target), "teleport to the same location"));
                })
                .step("line settings", scope -> settings(scope, controller, scope.get(HOLOGRAM)))
                .step("paged line", scope -> pagedLine(scope, controller, scope.get(HOLOGRAM)))
                .step("click actions", scope -> feature(scope, ClickActions.class, HologramScenarios::clickActions))
                .step("style", scope -> feature(scope, Styling.class, HologramScenarios::style))
                .step("more styles", scope -> feature(scope, Styling.class, styling -> styles(scope, styling)))
                .step("pages", scope -> feature(scope, Pages.class, HologramScenarios::pages))
                .step("view permission", scope -> feature(scope, ViewPermission.class, permission ->
                        Checks.changes(permission.setViewPermission("service.test.view"), "setViewPermission")
                                .tap(ignored -> Expect.equal(Optional.of("service.test.view"),
                                        permission.getViewPermission(), "getViewPermission()"))
                                .andThen(Checks.changes(permission.setViewPermission(null), "setViewPermission(null)"))
                                .tap(ignored -> Expect.absent(
                                        permission.getViewPermission(), "view permission after removing it"
                                ))))
                .step("visibility", scope -> feature(scope, Viewers.class, viewers ->
                        visible(viewers, false).andThen(visible(viewers, true))))
                .step("persistence", scope -> feature(scope, Persistence.class, persistence -> {
                    Expect.that(!persistence.isPersistent(), "a new hologram is persistent");
                    return persistent(persistence, true).andThen(persistent(persistence, false));
                }))
                .cleanup("delete hologram", HOLOGRAM, hologram -> delete(controller, hologram))
                .cleanup("hologram is gone", HOLOGRAM, hologram -> gone(controller, hologram))
                .build();
    }

    private static Scenario contents(
            final String subject, final HologramController controller, final Requirement<Location> hidden
    ) {
        return Scenario.builder(subject, "hologram contents")
                .description(
                        "Creates a disposable hologram with an item, a block and an entity each, where nobody sees them"
                )
                .selfCleaning()
                .requires(hidden)
                .setup("pick an unused name", NAME, scope -> unusedName(controller))
                .step("item",
                        scope -> content(scope, controller, hidden, HologramLine.item(ItemStack.of(Material.DIAMOND))))
                .step("block", scope -> content(
                        scope, controller, hidden, HologramLine.block(Material.STONE.createBlockData())
                ))
                .step("entity", scope -> content(scope, controller, hidden, HologramLine.entity(EntityType.PIG)))
                .step("mixed", scope -> content(
                        scope, controller, hidden, FIRST, HologramLine.item(ItemStack.of(Material.DIAMOND)), SECOND
                ))
                .cleanup("delete a hologram that is left", NAME, name -> Effect.defer(() -> controller.getHologram(name)
                        .<Effect<?>>map(hologram -> delete(controller, hologram))
                        .orElseGet(() -> Effect.succeed(true))))
                .build();
    }

    private static Effect<?> content(
            final Scope scope, final HologramController controller,
            final Requirement<Location> hidden, final HologramLine... lines
    ) {
        final var expected = List.of(lines);
        final var creation = controller.createHologram(scope.get(NAME), scope.get(hidden).clone(), expected);
        if (!controller.canDisplay(expected)) {
            scope.note("cannot be displayed");
            return creation.map(hologram -> false).recover(UnsupportedOperationException.class, unsupported -> true)
                    .tap(refused -> Expect.that(refused, "lines that cannot be displayed were accepted"));
        }
        return creation.flatMap(hologram -> Effect.sync(() -> {
            Expect.equal(expected, hologram.getLines(), "getLines()");
            return null;
        }).ensuring(delete(controller, hologram).andThen(gone(controller, hologram))));
    }

    private static Scenario forPlayer(
            final String subject, final HologramController controller, final Players players
    ) {
        final var player = players.requirement();
        return disposableHologram(
                Scenario.builder(subject, "hologram for a player")
                        .description("Creates a disposable hologram next to an online player, shows it to them and deletes it")
                        .mutating()
                        .requires(player),
                controller, scope -> {
                    final var target = scope.get(player);
                    return Effect.on(PaperEffects.entity(target), () -> target.getLocation());
                }
        )
                .step("visible by default", scope -> {
                    Expect.that(scope.get(HOLOGRAM).canSee(scope.get(player)), "the player cannot see a new hologram");
                    return Effect.succeed(true);
                })
                .step("viewers", scope -> feature(
                        scope, Viewers.class, viewers -> viewers(viewers, scope.get(HOLOGRAM), scope.get(player))
                ))
                .step("click handler", scope -> feature(
                        scope, Clickable.class, clickable -> clickHandler(clickable, controller.getPlugin())
                ))
                .step("page of the player", scope -> feature(scope, Pages.class, pages -> pages
                        .setPages(List.of(List.of(FIRST), List.of(SECOND)))
                        .andThen(Effect.defer(() -> pages.setPage(scope.get(player), 1)))
                        .tap(changed -> scope.note(
                                changed ? "shows page " + pages.getPage(scope.get(player)) : "page not changed"
                        ))))
                .step("private hologram", scope -> controller.getFeature(PrivateHolograms.class)
                        .<Effect<?>>map(holograms -> privateHologram(
                                controller, holograms, scope.get(LOCATION), scope.get(player)
                        ))
                        .orElseGet(() -> Effect.sync(() -> {
                            scope.note("not supported");
                            return true;
                        })))
                .cleanup("delete hologram", HOLOGRAM, hologram -> delete(controller, hologram))
                .cleanup("hologram is gone", HOLOGRAM, hologram -> gone(controller, hologram))
                .build();
    }

    /**
     * Adds the setups that pick a random name and a location and the step that creates the hologram there.
     */
    private static Scenario.Builder disposableHologram(
            final Scenario.Builder builder, final HologramController controller, final LocationSource source
    ) {
        return builder
                .setup("pick an unused name", NAME, scope -> unusedName(controller))
                .setup("find a location", LOCATION, source::locate)
                .step("create hologram", HOLOGRAM, scope ->
                        controller.createHologram(scope.get(NAME), scope.get(LOCATION), FIRST, SECOND));
    }

    private static Effect<String> unusedName(final HologramController controller) {
        return Effect.sync(() -> {
            final var name = Checks.disposableName("service-io-");
            Expect.absent(controller.getHologram(name), "hologram with a random name");
            return name;
        });
    }

    private static Effect<?> lines(final Hologram hologram) {
        Expect.equal(List.of(FIRST, SECOND), hologram.getLines(), "getLines()");
        return Checks.changes(hologram.editLines(lines -> lines.add(1, THIRD)), "editLines")
                .tap(ignored -> Expect.equal(
                        List.of(FIRST, THIRD, SECOND), hologram.getLines(), "getLines() after inserting a line"
                ))
                .andThen(Checks.changes(hologram.editLines(lines -> lines.set(0, SECOND)), "editLines"))
                .tap(ignored -> Expect.equal(
                        List.of(SECOND, THIRD, SECOND), hologram.getLines(), "getLines() after replacing a line"
                ))
                .andThen(Checks.unchanged(hologram.setLines(SECOND, THIRD, SECOND), "setLines with the same lines"))
                .andThen(Checks.changes(hologram.setLines(FIRST), "setLines"))
                .tap(ignored -> Expect.equal(List.of(FIRST), hologram.getLines(), "getLines() after setLines"));
    }

    private static Effect<?> style(final Styling styling) {
        final var before = styling.getStyle();
        final var style = before.withScale(2).withShadowed(!before.shadowed()).withSeeThrough(!before.seeThrough())
                .withBackground(Color.fromARGB(0x80FF0000));
        return Checks.changes(styling.editStyle(ignored -> style), "editStyle")
                .tap(ignored -> Expect.equal(style, styling.getStyle(), "getStyle()"))
                .andThen(Checks.unchanged(styling.editStyle(current -> current), "editStyle without a change"))
                .andThen(Checks.changes(styling.editStyle(ignored -> before), "editStyle"))
                .tap(ignored -> Expect.equal(before, styling.getStyle(), "getStyle() after restoring it"));
    }

    /**
     * Sets each setting of a line the plugin has, and checks that the line keeps it.
     */
    private static Effect<?> settings(final Scope scope, final HologramController controller, final Hologram hologram) {
        final var before = hologram.getLines();
        final var settings = Map.of("offset", FIRST.withOffset(0, 0.5f, 0.25f),
                "view permission", FIRST.withViewPermission("service.test.line"),
                "style", FIRST.withStyle(HologramStyle.DEFAULT.withShadowed(true).withScale(2)));
        return Effect.defer(() -> {
            Effect<?> changes = Effect.succeed(true);
            for (final var setting : settings.entrySet()) {
                final var lines = List.of(setting.getValue(), SECOND);
                if (!controller.canDisplay(lines)) scope.note("no " + setting.getKey());
                else changes = changes.andThen(Effect.defer(() -> hologram.setLines(lines)))
                        .tap(ignored -> Expect.equal(lines, hologram.getLines(), "getLines() with settings"))
                        .andThen(Effect.defer(
                                () -> Checks.unchanged(hologram.setLines(lines), "setLines with the same settings")
                        ));
            }
            return changes;
        }).andThen(Effect.defer(() -> hologram.setLines(before)))
                .tap(ignored -> Expect.equal(before, hologram.getLines(), "getLines() after removing settings"));
    }

    /**
     * Waits until the plugin turned the pages of a line a few times, which must not change what the line is. A plugin
     * without such lines has to refuse them.
     */
    private static Effect<?> pagedLine(
            final Scope scope, final HologramController controller, final Hologram hologram
    ) {
        final var before = hologram.getLines();
        final var lines = List.of(HologramLine.paged(Duration.ofMillis(100), FIRST, SECOND, THIRD), SECOND);
        if (!controller.canDisplay(lines)) {
            scope.note("no paged lines");
            return hologram.setLines(lines).map(ignored -> false)
                    .recover(UnsupportedOperationException.class, unsupported -> true)
                    .tap(refused -> {
                        Expect.that(refused, "a paged line that cannot be displayed was accepted");
                        Expect.equal(before, hologram.getLines(), "getLines() after refusing a paged line");
                    });
        }
        return Checks.changes(hologram.setLines(lines), "setLines with a paged line")
                .tap(ignored -> Expect.equal(lines, hologram.getLines(), "getLines() with a paged line"))
                .andThen(Effect.sleep(Duration.ofMillis(350)))
                .tap(ignored -> Expect.equal(lines, hologram.getLines(), "getLines() after the page turned"))
                .andThen(Effect.defer(
                        () -> Checks.unchanged(hologram.setLines(lines), "setLines with the same paged line")
                ))
                .andThen(Effect.defer(() -> Checks.changes(hologram.setLines(before), "setLines without a paged line")))
                .tap(ignored -> Expect.equal(before, hologram.getLines(), "getLines() after removing the paged line"));
    }

    private static Effect<?> clickActions(final ClickActions clickable) {
        final var actions = Map.of(
                ClickType.LEFT, List.of(
                        new ClickAction.PlayerCommand("help"), new ClickAction.ConsoleCommand("say {player}")
                ),
                ClickType.SHIFT_RIGHT, List.<ClickAction>of(
                        new ClickAction.Message(Component.text("Hello {player}", NamedTextColor.GOLD)),
                        new ClickAction.NextPage(), new ClickAction.ShowPage(0)
                )
        );
        Expect.equal(Map.of(), clickable.getClickActions(0), "getClickActions() of a new hologram");
        return Checks.changes(clickable.setClickActions(0, actions), "setClickActions")
                .tap(ignored -> Expect.equal(actions, clickable.getClickActions(0), "getClickActions()"))
                .andThen(Effect.defer(() -> Checks.unchanged(
                        clickable.setClickActions(0, actions), "setClickActions with the same actions"
                )))
                .andThen(Effect.defer(() -> Checks.changes(clickable.setClickActions(0, Map.of()), "setClickActions")))
                .tap(ignored -> Expect.equal(
                        Map.of(), clickable.getClickActions(0), "getClickActions() after removing them"
                ));
    }

    private static Effect<?> clickHandler(final Clickable clickable, final Plugin plugin) {
        return Checks.changes(clickable.onClick(plugin, ignored -> {
        }), "onClick")
                .andThen(Checks.changes(clickable.removeClickHandler(plugin), "removeClickHandler"))
                .andThen(
                        Checks.unchanged(clickable.removeClickHandler(plugin), "removeClickHandler without a handler")
                );
    }

    private static Effect<?> privateHologram(
            final HologramController controller, final PrivateHolograms holograms,
            final Location location, final Player player
    ) {
        return unusedName(controller)
                .flatMap(name -> holograms.createPrivateHologram(name, location, List.of(player), List.of(FIRST)))
                .flatMap(hologram -> Effect.defer(() -> {
                    final var viewers = hologram.require(Viewers.class);
                    Expect.that(!viewers.isVisibleByDefault(), "a private hologram is visible by default");
                    Expect.that(hologram.canSee(player), "a viewer cannot see their private hologram");
                    Expect.equal(Set.of(player), viewers.getViewers(), "getViewers() of a private hologram");
                    return Checks.changes(viewers.removeViewer(player), "removeViewer");
                }).tap(ignored -> Expect.that(
                                !hologram.canSee(player), "a removed viewer still sees the private hologram"
                        ))
                        .ensuring(delete(controller, hologram)));
    }

    /**
     * Checks that a property either did not change, because the plugin does not have it, or has the new value.
     */
    private static void kept(
            final StringJoiner kept, final String name, final HologramStyle before, final HologramStyle expected,
            final HologramStyle actual, final Function<HologramStyle, @Nullable Object> property
    ) {
        if (Objects.equals(property.apply(before), property.apply(actual))) return;
        Expect.equal(property.apply(expected), property.apply(actual), name);
        kept.add(name);
    }

    /**
     * Notes which of the properties not every plugin has are kept, and checks that they can be removed.
     */
    private static Effect<?> styles(final Scope scope, final Styling styling) {
        final var before = styling.getStyle();
        final var style = before.withTextOpacity(200)
                .withGlowColor(Color.fromRGB(0xFF5555))
                .withViewDistance(32)
                .withLineWidth(120)
                .withShadow(1, 0.5f);
        return styling.editStyle(ignored -> style).tap(ignored -> {
            final var after = styling.getStyle();
            final var kept = new StringJoiner(", ", "keeps ", "").setEmptyValue("keeps none of the others");
            kept(kept, "text opacity", before, style, after, HologramStyle::textOpacity);
            kept(kept, "glow color", before, style, after, HologramStyle::glowColor);
            kept(kept, "view distance", before, style, after, HologramStyle::viewDistance);
            kept(kept, "line width", before, style, after, HologramStyle::lineWidth);
            kept(kept, "shadow radius", before, style, after, HologramStyle::shadowRadius);
            kept(kept, "shadow strength", before, style, after, HologramStyle::shadowStrength);
            scope.note(kept.toString());
        }).andThen(Effect.defer(() -> styling.editStyle(ignored -> before)))
                .tap(ignored -> Expect.equal(before, styling.getStyle(), "getStyle() after restoring it"));
    }

    private static Effect<?> pages(final Pages pages) {
        final var before = pages.getPages();
        final var changed = List.of(List.of(FIRST), List.of(SECOND, THIRD));
        return Checks.changes(pages.setPages(changed), "setPages")
                .tap(ignored -> Expect.equal(changed, pages.getPages(), "getPages()"))
                .andThen(Checks.changes(pages.setPages(before), "setPages"))
                .tap(ignored -> Expect.equal(before, pages.getPages(), "getPages() after restoring them"));
    }

    private static Effect<?> visible(final Viewers viewers, final boolean visible) {
        return Checks.changes(viewers.setVisibleByDefault(visible), "setVisibleByDefault(" + visible + ")")
                .tap(ignored -> Expect.equal(visible, viewers.isVisibleByDefault(), "isVisibleByDefault()"));
    }

    private static Effect<?> viewers(final Viewers viewers, final Hologram hologram, final Player player) {
        return visible(viewers, false)
                .tap(ignored -> Expect.that(!hologram.canSee(player), "the player sees a hidden hologram"))
                .andThen(Checks.changes(viewers.addViewer(player), "addViewer"))
                .tap(ignored -> {
                    Expect.that(hologram.canSee(player), "the player does not see the hologram as a viewer");
                    Expect.that(viewers.getViewers().contains(player), "getViewers() does not contain the player");
                })
                .andThen(Checks.unchanged(viewers.addViewer(player), "addViewer for a viewer"))
                .andThen(Checks.changes(viewers.removeViewer(player), "removeViewer"))
                .tap(ignored -> Expect.that(!hologram.canSee(player), "the player still sees the hologram"))
                .andThen(visible(viewers, true));
    }

    private static Effect<?> persistent(final Persistence persistence, final boolean persistent) {
        return Checks.changes(persistence.setPersistent(persistent), "setPersistent(" + persistent + ")")
                .tap(ignored -> Expect.equal(persistent, persistence.isPersistent(), "isPersistent()"));
    }

    private static <T extends Feature> Effect<?> feature(
            final Scope scope, final Class<T> feature, final Function<T, Effect<?>> check
    ) {
        return Effect.defer(() -> scope.get(HOLOGRAM).getFeature(feature).map(check).orElseGet(() -> {
            scope.note("not supported");
            return Effect.succeed(true);
        }));
    }

    private static void expectAt(final Location expected, final Hologram hologram) {
        final var location = hologram.getLocation();
        Expect.equal(expected.getWorld(), location.getWorld(), "world of the hologram");
        Expect.that(location.distanceSquared(expected) < 1.0E-6, "the hologram is at " + location.toVector()
                + " instead of " + expected.toVector());
    }

    private static Effect<?> delete(final HologramController controller, final Hologram hologram) {
        return controller.deleteHologram(hologram).tap(deleted -> Expect.that(deleted, "the disposable hologram '"
                + hologram.getName() + "' could not be deleted and remains in " + controller.getName()));
    }

    private static Effect<?> gone(final HologramController controller, final Hologram hologram) {
        return Effect.sync(
                        () -> Expect.absent(controller.getHologram(hologram.getName()), "hologram after deleting it")
                )
                .andThen(
                        Checks.unchanged(controller.deleteHologram(hologram), "deleteHologram for a deleted hologram")
                );
    }

    /**
     * Finds where to create the hologram.
     */
    @FunctionalInterface
    private interface LocationSource {
        Effect<Location> locate(Scope scope) throws Exception;
    }
}
