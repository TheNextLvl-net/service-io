package net.thenextlvl.service.plugin.diagnostics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.Scope;
import net.thenextlvl.effect.Action;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterCapability;
import net.thenextlvl.service.character.CharacterController;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/**
 * The scenarios of a {@link CharacterController}. Characters the scenarios create have random names and are removed
 * again. A character that is spawned is visible to players nearby, so the scenario that spawns one next to a player is
 * {@link net.thenextlvl.diagnostics.Impact#MUTATING mutating} and only runs on request.
 */
final class CharacterScenarios {
    private static final Key<String> NAME = Key.of("unused character name");
    private static final Key<Character> CHARACTER = Key.of("character");
    private static final Key<Location> LOCATION = Key.of("location");

    private CharacterScenarios() {
    }

    static List<Scenario> create(final String subject, final CharacterController controller, final Players players) {
        return List.of(characters(subject, controller), lifecycle(subject, controller), spawned(subject, controller, players));
    }

    private static Scenario characters(final String subject, final CharacterController controller) {
        return Scenario.builder(subject, "characters")
                .description("Reads the capabilities and counts the characters")
                .readOnly()
                .check("capabilities", scope -> scope.note(Checks.capabilities(controller)))
                .step("count characters", scope -> Effect.sync(() -> {
                    scope.note(controller.getCharacters().count() + " character(s)");
                    return null;
                }))
                .build();
    }

    /**
     * Creates a character that is never spawned, so nobody sees it, and removes it again.
     */
    private static Scenario lifecycle(final String subject, final CharacterController controller) {
        return Scenario.builder(subject, "character lifecycle")
                .description("Creates a disposable character without spawning it, changes its properties and removes it")
                .selfCleaning()
                .setup("pick an unused name", NAME, scope -> Effect.sync(() -> {
                    final var name = Checks.disposableName("sio-");
                    Expect.absent(controller.getCharacter(name), "character with a random name");
                    return name;
                }))
                .step("create character", CHARACTER, scope -> Effect.sync(() -> {
                    final var character = controller.createCharacter(scope.get(NAME));
                    Expect.that(!character.isSpawned(), "a created character is spawned");
                    return character;
                }))
                .step("character is registered", scope -> sync(scope, character -> {
                    Expect.present(controller.getCharacter(scope.get(NAME)), "getCharacter(name)");
                    Expect.that(character.getName().equals(scope.get(NAME)), "getName() is not the name the character was created with");
                    scope.note("type: " + character.getType());
                    scope.note("display name: " + Checks.plain(character.getDisplayName()));
                }))
                .step("persistence", scope -> sync(scope, character -> persistence(scope, character)))
                .step("display name", scope -> sync(scope, character -> displayName(scope, character)))
                .step("collision and tab list", scope -> sync(scope, character -> {
                    final var collidable = character.isCollidable();
                    character.setCollidable(!collidable);
                    Checks.toggled(scope, "setCollidable", collidable, character.isCollidable());
                    character.setCollidable(collidable);
                    final var hidden = character.isTablistEntryHidden();
                    character.setTablistEntryHidden(!hidden);
                    Checks.toggled(scope, "setTablistEntryHidden", hidden, character.isTablistEntryHidden());
                    character.setTablistEntryHidden(hidden);
                }))
                .step("invulnerability", scope -> sync(scope, character -> {
                    final var invulnerable = character.isInvulnerable();
                    character.setInvulnerable(!invulnerable);
                    Checks.toggled(scope, "setInvulnerable", invulnerable, character.isInvulnerable());
                    character.setInvulnerable(invulnerable);
                }))
                .onlyIf(scope -> controller.hasCapability(CharacterCapability.HEALTH), "requires the HEALTH capability")
                .step("visibility", scope -> sync(scope, character -> {
                    final var visible = character.isVisibleByDefault();
                    Checks.changed(scope, "setVisibleByDefault", character.setVisibleByDefault(!visible), visible,
                            character.isVisibleByDefault(), !visible);
                    character.setVisibleByDefault(visible);
                    final var range = character.getDisplayRange();
                    character.setDisplayRange(range + 10);
                    Checks.toggled(scope, "setDisplayRange", range, character.getDisplayRange());
                    character.setDisplayRange(range);
                }))
                .step("viewers", scope -> sync(scope, character -> viewers(character, UUID.randomUUID())))
                .cleanup("remove character", CHARACTER, character -> Effect.sync(character::remove))
                .cleanup("character is gone", CHARACTER, character -> Effect.sync(() ->
                        Expect.absent(controller.getCharacter(character.getName()), "character after removing it")))
                .build();
    }

    /**
     * Spawns a character next to an online player, where it is visible, and removes it again.
     */
    private static Scenario spawned(final String subject, final CharacterController controller, final Players players) {
        final var player = players.requirement();
        final var actualEntities = "requires the ACTUAL_ENTITIES capability";
        return Scenario.builder(subject, "spawned character")
                .description("Spawns a disposable character next to an online player, moves, despawns and respawns it and removes it")
                .mutating()
                .requires(player)
                .setup("pick an unused name", NAME, scope -> Effect.sync(() -> {
                    final var name = Checks.disposableName("sio-");
                    Expect.absent(controller.getCharacter(name), "character with a random name");
                    return name;
                }))
                .setup("find the player's location", LOCATION, scope -> location(scope.get(player)))
                .step("spawn character", CHARACTER, scope -> atLocation(scope, () -> {
                    final var character = controller.spawnCharacter(scope.get(NAME), scope.get(LOCATION));
                    Expect.that(character.isSpawned(), "isSpawned is false after spawnCharacter");
                    return character;
                }))
                .step("lookups", scope -> atCharacter(scope, character -> {
                    Expect.present(controller.getCharacter(scope.get(NAME)), "getCharacter(name)");
                    character.getEntity().map(Entity::getUniqueId).ifPresentOrElse(
                            uuid -> Expect.present(controller.getCharacter(uuid), "getCharacter(uuid)"),
                            () -> scope.note("getCharacter(uuid) skipped: the character has no entity"));
                    final var world = Expect.present(character.getWorld(), "getWorld");
                    scope.note(controller.getCharacters(world).count() + " character(s) in " + world.key().asString());
                    scope.note(controller.getCharacters(scope.get(player)).count() + " character(s) for the player");
                }))
                .step("entity", scope -> atCharacter(scope, character -> {
                    final var entity = Expect.present(character.getEntity(), "getEntity");
                    Expect.present(controller.getCharacter(entity), "getCharacter(entity)");
                    Expect.that(controller.isCharacter(entity), "isCharacter is false for the character's entity");
                    if (entity instanceof final Player npc)
                        Expect.present(controller.getCharacter(npc), "getCharacter(player)");
                    scope.note("entity type: " + entity.getType());
                }))
                .onlyIf(scope -> controller.hasCapability(CharacterCapability.ACTUAL_ENTITIES), actualEntities)
                .step("tracking", scope -> atCharacter(scope, character -> {
                    final var target = scope.get(player);
                    scope.note("tracked by " + character.getTrackedBy().size() + " player(s), "
                            + character.getViewers().size() + " viewer(s)");
                    scope.note("tracked by the player: " + character.isTrackedBy(target) + ", the player can see it: " + character.canSee(target));
                    viewers(character, target.getUniqueId());
                }))
                .step("look around", scope -> atCharacter(scope, character -> {
                    character.lookAt(scope.get(LOCATION).clone().add(5, 0, 5));
                    character.lookAt(scope.get(player));
                }))
                .step("teleport", scope -> scope.get(CHARACTER).teleportAsync(scope.get(LOCATION).clone().add(0, 2, 0))
                        .tap(moved -> Expect.that(moved, "teleportAsync returned false")))
                .step("location and world", scope -> atCharacter(scope, character -> {
                    final var location = Expect.present(character.getLocation(), "getLocation");
                    scope.note("world: " + Checks.world(character.getWorld().orElse(null), "(none)"));
                    Expect.that(location.getWorld() != null, "the location has no world");
                }))
                .step("despawn and respawn", scope -> atCharacter(scope, character -> {
                    Expect.that(character.despawn(), "despawn returned false");
                    Expect.that(!character.isSpawned(), "isSpawned is true after despawn");
                    Expect.that(character.respawn(), "respawn returned false");
                    Expect.that(character.isSpawned(), "isSpawned is false after respawn");
                    Expect.that(character.despawn(), "despawn returned false after respawning");
                    Expect.that(character.spawn(scope.get(LOCATION)), "spawn(location) returned false");
                    Expect.that(character.isSpawned(), "isSpawned is false after spawn(location)");
                }))
                .cleanup("remove character", CHARACTER, character -> atLocation(character, character::remove))
                .cleanup("character is gone", CHARACTER, character -> Effect.sync(() ->
                        Expect.absent(controller.getCharacter(character.getName()), "character after removing it")))
                .build();
    }

    private static void persistence(final Scope scope, final Character character) {
        final var persistent = character.isPersistent();
        Checks.changed(scope, "setPersistent", character.setPersistent(!persistent), persistent, character.isPersistent(), !persistent);
        character.setPersistent(persistent);
        Expect.that(character.persist(), "persist returned false");
    }

    private static void displayName(final Scope scope, final Character character) {
        final var before = character.getDisplayName();
        character.setDisplayName(Component.text("ServiceIO Test Character", NamedTextColor.GOLD));
        Checks.toggled(scope, "setDisplayName", Checks.plain(before), Checks.plain(character.getDisplayName()));
        character.setDisplayName(before);
    }

    private static void viewers(final Character character, final UUID viewer) {
        if (character.addViewer(viewer)) {
            Expect.that(character.getViewers().contains(viewer), "addViewer returned true, but getViewers() does not contain the viewer");
            Expect.that(character.isViewer(viewer), "addViewer returned true, but isViewer is false");
        }
        if (character.removeViewer(viewer))
            Expect.that(!character.getViewers().contains(viewer), "removeViewer returned true, but getViewers() still contains the viewer");
        if (character.addViewers(List.of(viewer)))
            Expect.that(character.getViewers().contains(viewer), "addViewers returned true, but getViewers() does not contain the viewer");
        if (character.removeViewers(List.of(viewer)))
            Expect.that(!character.getViewers().contains(viewer), "removeViewers returned true, but getViewers() still contains the viewer");
    }

    private static Effect<Location> location(final Player player) {
        return Effect.on(PaperEffects.entity(player), () -> player.getLocation());
    }

    private static Effect<Character> atLocation(final Scope scope, final Callable<Character> action) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(scope.get(LOCATION)), action));
    }

    private static Effect<?> atLocation(final Character character, final Action action) {
        return Effect.defer(() -> character.getLocation()
                .map(location -> Effect.on(PaperEffects.region(location), action))
                .orElseGet(() -> Effect.sync(action)));
    }

    private static Effect<?> atCharacter(final Scope scope, final Consumer<Character> check) {
        return Effect.defer(() -> {
            final var character = scope.get(CHARACTER);
            final var location = character.getLocation().orElse(scope.get(LOCATION));
            return Effect.on(PaperEffects.region(location), () -> check.accept(character));
        });
    }

    private static Effect<?> sync(final Scope scope, final Consumer<Character> check) {
        return Effect.defer(() -> {
            final var character = scope.get(CHARACTER);
            return Effect.sync(() -> check.accept(character));
        });
    }
}
