package net.thenextlvl.service.plugin.diagnostics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.diagnostics.Availability;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Requirement;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.Scope;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramCapability;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.line.TextHologramLine;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.TextDisplay.TextAlignment;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The scenarios of a {@link HologramController}. Holograms the scenarios create have random names and are deleted
 * again. The background scenario places its hologram at the bottom of the world below the spawn point, where nobody
 * sees it; the scenario that places one next to a player is {@link net.thenextlvl.diagnostics.Impact#MUTATING
 * mutating} and only runs on request.
 */
final class HologramScenarios {
    private static final Key<String> NAME = Key.of("unused hologram name");
    private static final Key<Hologram> HOLOGRAM = Key.of("hologram");
    private static final Key<Location> LOCATION = Key.of("location");

    private HologramScenarios() {
    }

    static List<Scenario> create(
            final String subject, final HologramController controller, final Players players,
            final Supplier<? extends List<World>> worlds
    ) {
        return List.of(holograms(subject, controller), lifecycle(subject, controller, hidden(worlds)),
                forPlayer(subject, controller, players));
    }

    /**
     * Provides a location at the bottom of the first world, below its spawn point, where no player sees a hologram.
     */
    private static Requirement<Location> hidden(final Supplier<? extends List<World>> worlds) {
        return Requirement.of("hidden location", Effect.sync(() -> worlds.get().stream().findFirst()
                .map(world -> {
                    final var location = world.getSpawnLocation();
                    location.setY(world.getMinHeight());
                    return Availability.available(location);
                })
                .orElseGet(() -> Availability.unavailable("no world is loaded"))));
    }

    private static Scenario holograms(final String subject, final HologramController controller) {
        return Scenario.builder(subject, "holograms")
                .description("Reads the capabilities and counts the holograms")
                .readOnly()
                .check("capabilities", scope -> scope.note(Checks.capabilities(controller)))
                .step("count holograms", scope -> Effect.sync(() -> {
                    scope.note(controller.getHolograms().count() + " hologram(s)");
                    return null;
                }))
                .build();
    }

    private static Scenario lifecycle(final String subject, final HologramController controller, final Requirement<Location> hidden) {
        final var textLines = "requires the TEXT_LINES and MULTILINE capabilities";
        return disposableHologram(Scenario.builder(subject, "hologram lifecycle")
                .description("Creates a disposable hologram where nobody sees it, changes its properties and lines and deletes it")
                .selfCleaning()
                .requires(hidden), controller, scope -> Effect.succeed(scope.get(hidden).clone()))
                .step("hologram is registered", scope -> at(scope, hologram -> {
                    Expect.present(controller.getHologram(scope.get(NAME)), "getHologram(name)");
                    Expect.that(hologram.getName().equals(scope.get(NAME)), "getName() is not the name the hologram was created with");
                    final var world = hologram.getWorld();
                    scope.note(controller.getHolograms(world).count() + " hologram(s) in " + world.key().asString());
                }))
                .step("rename", scope -> at(scope, hologram -> {
                    final var name = hologram.getName();
                    final var renamed = name + "-renamed";
                    Checks.changed(scope, "setName", hologram.setName(renamed), "the name", sameOr(hologram.getName(), name, renamed), "the new name");
                    hologram.setName(name);
                    Expect.that(hologram.getName().equals(name), "the hologram could not be renamed back");
                }))
                .step("location and world", scope -> at(scope, hologram -> {
                    final var location = hologram.getLocation();
                    Expect.that(Objects.equals(location.getWorld(), hologram.getWorld()), "getLocation() and getWorld() disagree on the world");
                    scope.note("world: " + hologram.getWorld().key().asString());
                }))
                .step("teleport", HologramScenarios::teleport)
                .step("persistence", scope -> at(scope, hologram -> {
                    final var persistent = hologram.isPersistent();
                    Checks.changed(scope, "setPersistent", hologram.setPersistent(!persistent), persistent, hologram.isPersistent(), !persistent);
                    hologram.setPersistent(persistent);
                    scope.note("persist: " + (hologram.persist() ? "persisted" : "not persisted"));
                }))
                .step("view permission", scope -> at(scope, hologram -> {
                    final var before = hologram.getViewPermission().orElse(null);
                    Checks.changed(scope, "setViewPermission", hologram.setViewPermission("service.test.view"), before,
                            hologram.getViewPermission().orElse(null), "service.test.view");
                    hologram.setViewPermission(before);
                }))
                .step("visibility", scope -> at(scope, hologram -> {
                    final var visible = hologram.isVisibleByDefault();
                    Checks.changed(scope, "setVisibleByDefault", hologram.setVisibleByDefault(!visible), visible,
                            hologram.isVisibleByDefault(), !visible);
                    hologram.setVisibleByDefault(visible);
                    scope.note("tracked by " + hologram.getTrackedBy().count() + " player(s)");
                }))
                .step("viewers", scope -> at(scope, hologram -> viewers(scope, hologram, UUID.randomUUID())))
                .step("lines", scope -> at(scope, hologram -> {
                    Expect.equal((int) hologram.getLines().count(), hologram.getLineCount(), "getLineCount()");
                    scope.note(hologram.getLineCount() + " line(s)");
                }))
                .step("text line", scope -> at(scope, HologramScenarios::textLine))
                .onlyIf(scope -> controller.hasCapabilities(List.of(HologramCapability.TEXT_LINES, HologramCapability.MULTILINE)), textLines)
                .step("line management", scope -> at(scope, hologram -> lineManagement(scope, hologram)))
                .onlyIf(scope -> controller.hasCapabilities(List.of(HologramCapability.TEXT_LINES, HologramCapability.MULTILINE)), textLines)
                .cleanup("delete hologram", HOLOGRAM, hologram -> delete(controller, hologram))
                .cleanup("hologram is gone", HOLOGRAM, hologram -> Effect.sync(() ->
                        Expect.absent(controller.getHologram(hologram.getName()), "hologram after deleting it")))
                .build();
    }

    private static Scenario forPlayer(final String subject, final HologramController controller, final Players players) {
        final var player = players.requirement();
        return disposableHologram(Scenario.builder(subject, "hologram for a player")
                .description("Creates a disposable hologram next to an online player, shows it to them and deletes it")
                .mutating()
                .requires(player), controller, scope -> {
                    final var target = scope.get(player);
                    return Effect.on(PaperEffects.entity(target), () -> target.getLocation());
                })
                .step("holograms of the player", scope -> at(scope, hologram -> {
                    final var target = scope.get(player);
                    scope.note(controller.getHolograms(target).count() + " hologram(s) for the player");
                    scope.note("the player can see it: " + hologram.canSee(target) + ", tracked by the player: " + hologram.isTrackedBy(target));
                    viewers(scope, hologram, target.getUniqueId());
                }))
                .step("text for the player", scope -> at(scope, hologram -> {
                    final var target = scope.get(player);
                    final var line = hologram.addTextLine();
                    final var changed = line.setText(Component.text("Hello from ServiceIO", NamedTextColor.GOLD));
                    Expect.that(changed, "setText returned false");
                    Expect.present(line.getText(target), "getText(player)");
                    scope.note("the player can see the line: " + line.canSee(target));
                }))
                .onlyIf(scope -> controller.hasCapabilities(List.of(HologramCapability.TEXT_LINES, HologramCapability.MULTILINE)),
                        "requires the TEXT_LINES and MULTILINE capabilities")
                .cleanup("delete hologram", HOLOGRAM, hologram -> delete(controller, hologram))
                .cleanup("hologram is gone", HOLOGRAM, hologram -> Effect.sync(() ->
                        Expect.absent(controller.getHologram(hologram.getName()), "hologram after deleting it")))
                .build();
    }

    /**
     * Adds the setups that pick a random name and a location and the step that creates the hologram there.
     */
    private static Scenario.Builder disposableHologram(
            final Scenario.Builder builder, final HologramController controller, final LocationSource source
    ) {
        return builder
                .setup("pick an unused name", NAME, scope -> Effect.sync(() -> {
                    final var name = Checks.disposableName("service-io-");
                    Expect.absent(controller.getHologram(name), "hologram with a random name");
                    return name;
                }))
                .setup("find a location", LOCATION, source::locate)
                .step("create hologram", HOLOGRAM, scope -> Effect.defer(() -> Effect.on(PaperEffects.region(scope.get(LOCATION)),
                        () -> controller.createHologram(scope.get(NAME), scope.get(LOCATION)))));
    }

    private static Effect<?> teleport(final Scope scope) {
        return Effect.defer(() -> {
            final var hologram = scope.get(HOLOGRAM);
            final var target = scope.get(LOCATION).clone().add(0, 2, 0);
            return hologram.teleportAsync(target).flatMap(moved -> at(scope, ignored -> {
                Expect.that(moved, "teleportAsync returned false");
                final var location = hologram.getLocation();
                Expect.that(Objects.equals(location.getWorld(), target.getWorld()) && location.distanceSquared(target) == 0,
                        "teleportAsync returned true, but the hologram is at " + location.getX() + ", " + location.getY() + ", " + location.getZ());
            }));
        });
    }

    private static void viewers(final Scope scope, final Hologram hologram, final UUID viewer) {
        final var before = hologram.isViewer(viewer);
        viewer(scope, "addViewer", hologram, viewer, () -> hologram.addViewer(viewer), true);
        viewer(scope, "addViewers", hologram, viewer, () -> hologram.addViewers(List.of(viewer)), true);
        scope.note(hologram.getViewers().size() + " viewer(s)");
        viewer(scope, "removeViewer", hologram, viewer, () -> hologram.removeViewer(viewer), false);
        hologram.addViewer(viewer);
        viewer(scope, "removeViewers", hologram, viewer, () -> hologram.removeViewers(List.of(viewer)), false);
        if (before) hologram.addViewer(viewer);
    }

    private static void viewer(final Scope scope, final String what, final Hologram hologram, final UUID viewer,
                               final BooleanSupplier change, final boolean expected) {
        final var before = hologram.isViewer(viewer);
        Checks.changed(scope, what, change.getAsBoolean(), before, hologram.isViewer(viewer), expected);
    }

    private static void textLine(final Hologram hologram) {
        final var count = hologram.getLineCount();
        final var line = hologram.addTextLine();
        Expect.equal(count + 1, hologram.getLineCount(), "getLineCount() after addTextLine");
        Expect.that(hologram.hasLine(line), "hasLine is false for the added line");
        Expect.that(line.getHologram() == hologram, "the line does not return its hologram");
        Expect.equal(hologram.getWorld(), line.getWorld(), "world of the line");
        textProperties(line);
        Expect.present(hologram.getLine(hologram.getLineIndex(line)), "getLine(index)");
        Expect.present(hologram.getLine(hologram.getLineIndex(line), TextHologramLine.class), "getLine(index, TextHologramLine.class)");
    }

    private static void textProperties(final TextHologramLine line) {
        final var unparsed = line.getUnparsedText().orElse(null);
        expectChanged("setUnparsedText", line.setUnparsedText("<gold>Unparsed test</gold>"), unparsed,
                line.getUnparsedText().orElse(null), "<gold>Unparsed test</gold>");
        line.setUnparsedText(unparsed);
        final var width = line.getLineWidth();
        expectChanged("setLineWidth", line.setLineWidth(width == 200 ? 150 : 200), width, line.getLineWidth(), width == 200 ? 150 : 200);
        line.setLineWidth(width);
        final var background = line.getBackgroundColor().orElse(null);
        expectChanged("setBackgroundColor", line.setBackgroundColor(Color.RED), background, line.getBackgroundColor().orElse(null), Color.RED);
        line.setBackgroundColor(background);
        final var opacity = line.getTextOpacity();
        expectChanged("setTextOpacity", line.setTextOpacity(opacity == 100 ? 50 : 100), opacity, line.getTextOpacity(), opacity == 100 ? 50 : 100);
        line.setTextOpacity(opacity);
        final var shadowed = line.isShadowed();
        expectChanged("setShadowed", line.setShadowed(!shadowed), shadowed, line.isShadowed(), !shadowed);
        line.setShadowed(shadowed);
        final var seeThrough = line.isSeeThrough();
        expectChanged("setSeeThrough", line.setSeeThrough(!seeThrough), seeThrough, line.isSeeThrough(), !seeThrough);
        line.setSeeThrough(seeThrough);
        final var defaultBackground = line.isDefaultBackground();
        expectChanged("setDefaultBackground", line.setDefaultBackground(!defaultBackground), defaultBackground,
                line.isDefaultBackground(), !defaultBackground);
        line.setDefaultBackground(defaultBackground);
        final var alignment = line.getAlignment();
        final var other = alignment == TextAlignment.CENTER ? TextAlignment.LEFT : TextAlignment.CENTER;
        expectChanged("setAlignment", line.setAlignment(other), alignment, line.getAlignment(), other);
        line.setAlignment(alignment);
        final var permission = line.getViewPermission().orElse(null);
        expectChanged("setViewPermission (line)", line.setViewPermission("service.test.line.view"), permission,
                line.getViewPermission().orElse(null), "service.test.line.view");
        line.setViewPermission(permission);
    }

    private static void lineManagement(final Scope scope, final Hologram hologram) {
        hologram.addTextLine();
        hologram.addTextLine();
        Expect.that(hologram.getLineCount() >= 2, "expected at least 2 lines after adding two, but there are " + hologram.getLineCount());
        Expect.that(hologram.swapLines(0, 1), "swapLines(0, 1) returned false");
        Expect.that(hologram.moveLine(1, 0), "moveLine(1, 0) returned false");
        final var line = Expect.present(hologram.getLine(0), "getLine(0)");
        scope.note("type of line 0: " + line.getType());
        Expect.that(hologram.hasLine(line), "hasLine is false for line 0");
        Expect.that(hologram.removeLine(line), "removeLine returned false");
        Expect.that(!hologram.hasLine(line), "hasLine is still true after removeLine");
        final var before = hologram.getLineCount();
        Checks.changed(scope, "clearLines", hologram.clearLines(), before, hologram.getLineCount(), 0);
    }

    private static <T> void expectChanged(final String what, final boolean result, final T before, final T after, final T expected) {
        if (result)
            Expect.that(Objects.equals(after, expected), what + " returned true, but the value is " + after + " instead of " + expected);
        else
            Expect.that(Objects.equals(after, before), what + " returned false, but the value changed from " + before + " to " + after);
    }

    private static String sameOr(final String actual, final String name, final String renamed) {
        if (actual.equals(name)) return "the name";
        if (actual.equals(renamed)) return "the new name";
        return actual;
    }

    private static Effect<?> delete(final HologramController controller, final Hologram hologram) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(hologram.getLocation()), () -> {
            Expect.that(controller.deleteHologram(hologram), "the disposable hologram '" + hologram.getName()
                    + "' could not be deleted and remains in " + controller.getName());
        }));
    }

    private static Effect<?> at(final Scope scope, final Consumer<Hologram> check) {
        return Effect.defer(() -> {
            final var hologram = scope.get(HOLOGRAM);
            return Effect.on(PaperEffects.region(hologram.getLocation()), () -> check.accept(hologram));
        });
    }

    /**
     * Finds where to create the hologram.
     */
    @FunctionalInterface
    private interface LocationSource {
        Effect<Location> locate(Scope scope) throws Exception;
    }
}
