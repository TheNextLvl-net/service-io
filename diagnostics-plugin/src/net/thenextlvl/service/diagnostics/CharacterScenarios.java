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
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.character.Skin;
import net.thenextlvl.service.character.feature.ClickActions;
import net.thenextlvl.service.character.feature.Collision;
import net.thenextlvl.service.character.feature.Equipment;
import net.thenextlvl.service.character.feature.Glowing;
import net.thenextlvl.service.character.feature.Invulnerability;
import net.thenextlvl.service.character.feature.LookAtPlayers;
import net.thenextlvl.service.character.feature.Scale;
import net.thenextlvl.service.character.feature.Skinnable;
import net.thenextlvl.service.character.feature.TabList;
import net.thenextlvl.service.character.feature.ViewDistance;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.feature.ViewPermission;
import net.thenextlvl.service.feature.Viewers;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Unmodifiable;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

final class CharacterScenarios {
    private static final Key<Character> CHARACTER = Key.of("character");
    private static final Key<Location> LOCATION = Key.of("location");
    private static final Skin SKIN = new Skin(Base64.getEncoder().encodeToString("""
            {"textures":{"SKIN":{"url":"http://textures.minecraft.net/texture/\
            1a4af718455d4aab528e7a61f86fa25e6a369d1768dcb13f7df319a713eb810b"}}}""".getBytes(StandardCharsets.UTF_8)),
            "dGVzdA==");

    private CharacterScenarios() {
    }

    static @Unmodifiable List<Scenario> create(
            final String subject, final CharacterController controller, final Players players,
            final Supplier<? extends List<World>> worlds
    ) {
        final var hidden = Checks.hidden(worlds);
        return List.of(characters(subject, controller), lifecycle(subject, controller, hidden),
                types(subject, controller, hidden), forPlayer(subject, controller, players));
    }

    private static Scenario characters(final String subject, final CharacterController controller) {
        return Scenario.builder(subject, "characters")
                .description("Reads every character")
                .readOnly()
                .step("read characters", scope -> Effect.sync(() -> {
                    final var characters = controller.getCharacters();
                    characters.forEach(character -> Expect.equal(Optional.of(character),
                            controller.getCharacter(character.getId()), "getCharacter('" + character.getId() + "')"));
                    Expect.absent(controller.getCharacter("service-io unknown"), "character with an unknown ID");
                    scope.note(characters.size() + " character(s)");
                    return null;
                }))
                .build();
    }

    private static Scenario lifecycle(
            final String subject, final CharacterController controller, final Requirement<Location> hidden
    ) {
        return Scenario.builder(subject, "character lifecycle")
                .description("Creates a disposable character where nobody sees it, changes everything about it and deletes it")
                .selfCleaning()
                .requires(hidden)
                .setup("find a location", LOCATION, scope -> Effect.succeed(scope.get(hidden).clone()))
                .step("create character", CHARACTER,
                        scope -> create(controller, scope.get(LOCATION), EntityType.PLAYER))
                .step("wait until it is spawned", scope -> Effect.sleep(Duration.ofMillis(500)))
                .step("character is registered", scope -> Effect.sync(() -> {
                    final var character = scope.get(CHARACTER);
                    Expect.equal(
                            Optional.of(character), controller.getCharacter(character.getId()), "getCharacter(id)"
                    );
                    Expect.that(controller.getCharacters().contains(character),
                            "getCharacters() does not contain the character");
                    Expect.equal(EntityType.PLAYER, character.getType(), "getType()");
                    Expect.that(character.isSpawned(), "a new character is not spawned");
                    character.unwrap(Entity.class).ifPresentOrElse(
                            entity -> Expect.equal(
                                    Optional.of(character), controller.getCharacter(entity), "getCharacter(entity)"
                            ),
                            () -> scope.note("has no entity")
                    );
                    return null;
                }))
                .step("display name", scope -> {
                    final var character = scope.get(CHARACTER);
                    final var name = Component.text("ServiceIO ", NamedTextColor.GOLD)
                            .append(Component.text("Test", NamedTextColor.AQUA));
                    return displayName(character, name)
                            .andThen(displayName(character, Component.empty()))
                            .andThen(displayName(character, name));
                })
                .step("teleport", scope -> {
                    final var character = scope.get(CHARACTER);
                    final var target = scope.get(LOCATION).clone().add(0, 2, 0);
                    return Checks.changes(character.teleport(target), "teleport")
                            .tap(ignored -> expectAt(target, character));
                })
                .step("look at", scope -> lookAt(scope.get(CHARACTER)))
                .step("despawn and spawn", scope -> {
                    final var character = scope.get(CHARACTER);
                    return spawned(character, false)
                            .andThen(Effect.defer(() -> {
                                final var target = scope.get(LOCATION).clone().add(1, 3, 0);
                                return Checks.changes(character.teleport(target), "teleport while not spawned")
                                        .tap(ignored -> expectAt(target, character));
                            }))
                            .andThen(spawned(character, true)).andThen(Effect.sleep(Duration.ofMillis(500)));
                })
                .step("skin", scope -> property(scope, Skinnable.class, "skin", Skinnable::getSkin,
                        (feature, skin) -> feature.setSkin(skin.orElse(null)), ignored -> Optional.of(SKIN)))
                .step("equipment", scope -> property(scope, Equipment.class, "item",
                        feature -> feature.getItem(EquipmentSlot.HAND),
                        (feature, item) -> feature.setItem(EquipmentSlot.HAND, item),
                        ignored -> ItemStack.of(Material.DIAMOND_SWORD)))
                .step("glowing", scope -> property(scope, Glowing.class, "glow color", Glowing::getGlowColor,
                        (feature, color) -> feature.setGlowColor(color.orElse(null)),
                        ignored -> Optional.of(NamedTextColor.RED)))
                .step("look at players", scope -> property(scope, LookAtPlayers.class, "look range",
                        LookAtPlayers::getLookRange, LookAtPlayers::setLookRange, range -> range + 7))
                .step("scale", scope -> property(
                        scope, Scale.class, "scale", Scale::getScale, Scale::setScale, scale -> scale + 0.5
                ))
                .step("collision", scope -> property(scope, Collision.class, "collision", Collision::isCollidable,
                        Collision::setCollidable, collidable -> !collidable))
                .step("tab list", scope -> property(
                        scope, TabList.class, "tab list entry", TabList::isListed, TabList::setListed, listed -> !listed
                ))
                .step("invulnerability", scope -> property(scope, Invulnerability.class, "invulnerability",
                        Invulnerability::isInvulnerable, Invulnerability::setInvulnerable,
                        invulnerable -> !invulnerable))
                .step("view distance", scope -> property(scope, ViewDistance.class, "view distance",
                        ViewDistance::getViewDistance,
                        (feature, distance) -> feature.setViewDistance(distance.orElse(null)),
                        ignored -> Optional.of(24)))
                .step("view permission", scope -> property(scope, ViewPermission.class, "view permission",
                        ViewPermission::getViewPermission,
                        (feature, permission) -> feature.setViewPermission(permission.orElse(null)),
                        ignored -> Optional.of("service.test.view")))
                .step("visibility", scope -> property(scope, Viewers.class, "default visibility",
                        Viewers::isVisibleByDefault, Viewers::setVisibleByDefault, visible -> !visible))
                .step("click actions", scope -> property(scope, ClickActions.class, "click actions",
                        ClickActions::getClickActions, ClickActions::setClickActions, ignored -> Map.of(
                                ClickType.LEFT, List.of(new ClickAction.PlayerCommand("help"),
                                        new ClickAction.ConsoleCommand("say {player}")),
                                ClickType.RIGHT, List.of(
                                        new ClickAction.Message(Component.text("Hello", NamedTextColor.GOLD))
                                )
                        )))
                .step("persistence",
                        scope -> feature(scope, Persistence.class, persistence -> persistence(scope, persistence)))
                .cleanup("delete character", CHARACTER, character -> delete(controller, character))
                .cleanup("character is gone", CHARACTER, character -> gone(controller, character))
                .build();
    }

    private static Scenario types(
            final String subject, final CharacterController controller, final Requirement<Location> hidden
    ) {
        return Scenario.builder(subject, "character types")
                .description("Creates a disposable character that is no player where nobody sees it, and tries a type characters cannot have")
                .selfCleaning()
                .requires(hidden)
                .step("create character", CHARACTER, scope -> create(controller, scope.get(hidden).clone(),
                        controller.canCreate(EntityType.PIG) ? EntityType.PIG : EntityType.PLAYER))
                .step("type", scope -> Effect.sync(() -> {
                    final var character = scope.get(CHARACTER);
                    scope.note("has the type " + character.getType());
                    Expect.equal(controller.canCreate(EntityType.PIG) ? EntityType.PIG : EntityType.PLAYER,
                            character.getType(), "getType()");
                    if (character.getType() == EntityType.PIG)
                        Expect.that(!character.hasFeature(Skinnable.class), "a pig has the skin of a player");
                    return null;
                }))
                .step("refused type", scope -> {
                    final var refused = Arrays.stream(EntityType.values())
                            .filter(type -> !controller.canCreate(type))
                            .toList();
                    scope.note(refused.size() + " type(s) are not supported");
                    if (refused.isEmpty()) return Effect.succeed(true);
                    return create(controller, scope.get(hidden).clone(), refused.getFirst())
                            .flatMap(character -> delete(controller, character)).map(ignored -> false)
                            .recover(UnsupportedOperationException.class, unsupported -> true)
                            .tap(failed -> Expect.that(
                                    failed, "a character with the type " + refused.getFirst() + " was created"
                            ));
                })
                .cleanup("delete character", CHARACTER, character -> delete(controller, character))
                .cleanup("character is gone", CHARACTER, character -> gone(controller, character))
                .build();
    }

    private static Scenario forPlayer(
            final String subject, final CharacterController controller, final Players players
    ) {
        final var player = players.requirement();
        return Scenario.builder(subject, "character for a player")
                .description("Creates a disposable character next to an online player, shows it to them and deletes it")
                .mutating()
                .requires(player)
                .setup("find the location of the player", LOCATION, scope -> {
                    final var target = scope.get(player);
                    return Effect.on(PaperEffects.entity(target), () -> target.getLocation());
                })
                .step("create character", CHARACTER,
                        scope -> create(controller, scope.get(LOCATION), EntityType.PLAYER))
                .step("wait until it is spawned", scope -> Effect.sleep(Duration.ofMillis(500)))
                .step("visible by default", scope -> {
                    Expect.that(
                            scope.get(CHARACTER).canSee(scope.get(player)), "the player cannot see a new character"
                    );
                    return Effect.succeed(true);
                })
                .step("viewers", scope -> feature(
                        scope, Viewers.class, viewers -> viewers(viewers, scope.get(CHARACTER), scope.get(player))
                ))
                .cleanup("delete character", CHARACTER, character -> delete(controller, character))
                .cleanup("character is gone", CHARACTER, character -> gone(controller, character))
                .build();
    }

    private static Effect<Character> create(
            final CharacterController controller, final Location location, final EntityType type
    ) {
        return Effect.defer(() -> controller.createCharacter(Checks.disposableName("sio-"), location, type));
    }

    private static Effect<?> displayName(final Character character, final Component name) {
        return Effect.defer(() -> Checks.changes(character.setDisplayName(name), "setDisplayName"))
                .tap(ignored -> Expect.equal(
                        new TextLine(name), new TextLine(character.getDisplayName()), "getDisplayName()"
                ))
                .andThen(Effect.defer(
                        () -> Checks.unchanged(character.setDisplayName(name), "setDisplayName with the same name")
                ));
    }

    private static Effect<?> lookAt(final Character character) {
        final var before = character.getLocation();
        final var target = before.clone().add(before.getYaw() > 45 ? -5 : 5, 0, 5);
        return character.lookAt(target).tap(ignored -> {
            expectAt(before, character);
            final var expected = before.clone().setDirection(target.toVector().subtract(before.toVector())).getYaw();
            final var difference = Math.abs(Location.normalizeYaw(expected - character.getLocation().getYaw()));
            Expect.that(difference < 2,
                    "the character looks at " + character.getLocation().getYaw() + " instead of " + expected);
        });
    }

    private static Effect<?> spawned(final Character character, final boolean spawned) {
        return Effect.defer(() -> Checks.changes(character.setSpawned(spawned), "setSpawned(" + spawned + ")"))
                .tap(ignored -> Expect.equal(spawned, character.isSpawned(), "isSpawned()"))
                .andThen(Effect.defer(
                        () -> Checks.unchanged(character.setSpawned(spawned), "setSpawned(" + spawned + ") again")
                ));
    }

    /**
     * Changes a property, checks that the character keeps it and restores it.
     */
    private static <F extends Feature, T> Effect<?> property(
            final Scope scope, final Class<F> type, final String name, final Function<F, T> getter,
            final BiFunction<F, T, Effect<Boolean>> setter, final UnaryOperator<T> change
    ) {
        return feature(scope, type, feature -> {
            final var before = getter.apply(feature);
            final var changed = change.apply(before);
            scope.note(before + " -> " + changed);
            return Checks.changes(setter.apply(feature, changed), "changing the " + name)
                    .tap(ignored -> Expect.equal(changed, getter.apply(feature), name))
                    .andThen(Effect.defer(
                            () -> Checks.unchanged(setter.apply(feature, changed), "setting the same " + name)
                    ))
                    .andThen(Effect.defer(() -> Checks.changes(setter.apply(feature, before), "restoring the " + name)))
                    .tap(ignored -> Expect.equal(before, getter.apply(feature), name + " after restoring it"));
        });
    }

    private static Effect<?> viewers(final Viewers viewers, final Character character, final Player player) {
        return visible(viewers, false)
                .tap(ignored -> Expect.that(!character.canSee(player), "the player sees a hidden character"))
                .andThen(Effect.defer(() -> Checks.changes(viewers.addViewer(player), "addViewer")))
                .tap(ignored -> {
                    Expect.that(character.canSee(player), "the player does not see the character as a viewer");
                    Expect.that(viewers.getViewers().contains(player), "getViewers() does not contain the player");
                })
                .andThen(Effect.defer(() -> Checks.unchanged(viewers.addViewer(player), "addViewer for a viewer")))
                .andThen(Effect.defer(() -> Checks.changes(viewers.removeViewer(player), "removeViewer")))
                .tap(ignored -> Expect.that(!character.canSee(player), "the player still sees the character"))
                .andThen(visible(viewers, true))
                .tap(ignored -> Expect.that(
                        character.canSee(player), "the player cannot see the character after showing it to everyone"
                ));
    }

    private static Effect<?> visible(final Viewers viewers, final boolean visible) {
        return Effect.defer(() -> Checks.changes(
                        viewers.setVisibleByDefault(visible), "setVisibleByDefault(" + visible + ")"
                ))
                .tap(ignored -> Expect.equal(visible, viewers.isVisibleByDefault(), "isVisibleByDefault()"));
    }

    /**
     * Saves the character, which some plugins only undo by deleting it.
     */
    private static Effect<?> persistence(final Scope scope, final Persistence persistence) {
        Expect.that(!persistence.isPersistent(), "a new character is persistent");
        return Checks.changes(persistence.setPersistent(true), "setPersistent(true)")
                .tap(ignored -> Expect.that(
                        persistence.isPersistent(), "the character is not persistent after setPersistent(true)"
                ))
                .andThen(Effect.defer(() -> Checks.changes(persistence.setPersistent(false), "setPersistent(false)"))
                        .map(ignored -> true).recover(UnsupportedOperationException.class, unsupported -> false))
                .tap(removed -> {
                    if (!removed) scope.note("a saved character stays saved until it is deleted");
                    Expect.equal(!removed, persistence.isPersistent(), "isPersistent() after setPersistent(false)");
                });
    }

    private static <T extends Feature> Effect<?> feature(
            final Scope scope, final Class<T> feature, final Function<T, Effect<?>> check
    ) {
        return Effect.defer(() -> scope.get(CHARACTER).getFeature(feature).map(check).orElseGet(() -> {
            scope.note("not supported");
            return Effect.succeed(true);
        }));
    }

    private static void expectAt(final Location expected, final Character character) {
        final var location = character.getLocation();
        Expect.equal(expected.getWorld(), location.getWorld(), "world of the character");
        Expect.that(location.distanceSquared(expected) < 0.01, "the character is at " + location.toVector()
                + " instead of " + expected.toVector());
    }

    private static Effect<?> delete(final CharacterController controller, final Character character) {
        return Effect.defer(() -> controller.deleteCharacter(character)).tap(deleted -> Expect.that(deleted,
                "the disposable character '"
                        + character.getId() + "' could not be deleted and remains in " + controller.getName()));
    }

    private static Effect<?> gone(final CharacterController controller, final Character character) {
        return Effect.sync(
                        () -> Expect.absent(controller.getCharacter(character.getId()), "character after deleting it")
                )
                .andThen(Effect.defer(() -> Checks.unchanged(
                        controller.deleteCharacter(character), "deleteCharacter for a deleted character"
                )));
    }
}
