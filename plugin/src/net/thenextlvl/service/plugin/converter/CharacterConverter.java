package net.thenextlvl.service.plugin.converter;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterController;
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
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiFunction;
import java.util.function.Function;

final class CharacterConverter extends Converter<CharacterController> {
    private final AtomicBoolean savesUnknown = new AtomicBoolean();

    public CharacterConverter(final Plugin plugin, final CharacterController source, final CharacterController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return Effect.sync(this::pending)
                .flatMap(pending -> isolateAll(pending, CharacterConverter::describe, this::convert))
                .tap(ignored -> {
                    if (savesUnknown.get())
                        report.warn("The target does not tell whether it saves characters, check that they are still there after a restart");
                });
    }

    private static String describe(final Character character) {
        return "character '" + name(character) + "' (" + character.getId() + ")";
    }

    /**
     * Makes a name every plugin accepts out of what players see, or of the ID if that has no such characters.
     */
    private static String name(final Character character) {
        final var name = clean(PlainTextComponentSerializer.plainText().serialize(character.getDisplayName()));
        return name.isEmpty() ? clean(character.getId()) : name;
    }

    private static String clean(final String name) {
        final var clean = name.strip().replaceAll("\\s+", "_").replaceAll("[^A-Za-z0-9_-]", "");
        return clean.substring(0, Math.min(clean.length(), 16));
    }

    /**
     * Returns the characters to convert. IDs differ between plugins, so a character counts as converted if the target
     * has one of the same type and name at its location.
     */
    private List<Character> pending() {
        final var existing = target.getCharacters();
        final var characters = source.getCharacters().stream().filter(character -> {
            if (existing.stream().noneMatch(other -> isSame(character, other))) return true;
            report.warn("The target already has " + describe(character) + ", it was not converted");
            return false;
        }).toList();
        characters.stream().filter(character -> !target.canCreate(character.getType())).forEach(character ->
                report.block("The target has no characters of the type " + character.getType()
                        + ", like " + describe(character)));
        return report.isBlocked() ? List.of() : characters;
    }

    /**
     * Ignores the height, because characters of some plugins fall to the ground.
     */
    private static boolean isSame(final Character character, final Character other) {
        final var location = character.getLocation();
        final var existing = other.getLocation();
        return character.getType() == other.getType() && name(character).equals(name(other))
                && location.getWorld().equals(existing.getWorld())
                && Math.abs(location.getX() - existing.getX()) < 0.1
                && Math.abs(location.getZ() - existing.getZ()) < 0.1;
    }

    private Effect<?> convert(final Character character) {
        final var what = describe(character);
        return create(character).flatMap(created -> created.setDisplayName(character.getDisplayName())
                .tap(ignored -> report.expectEqual(new TextLine(character.getDisplayName()).text(),
                        new TextLine(created.getDisplayName()).text(), what + ": display name"))
                .andThen(copy(what, "default visibility", character, created, Viewers.class,
                        Viewers::isVisibleByDefault, Viewers::setVisibleByDefault, true))
                .andThen(copyViewers(what, character, created))
                .andThen(copy(what, "view permission", character, created, ViewPermission.class,
                        ViewPermission::getViewPermission,
                        (feature, permission) -> feature.setViewPermission(permission.orElse(null)), Optional.empty()))
                .andThen(copy(what, "view distance", character, created, ViewDistance.class,
                        ViewDistance::getViewDistance,
                        (feature, distance) -> feature.setViewDistance(distance.orElse(null)), Optional.empty()))
                .andThen(copy(what, "skin", character, created, Skinnable.class, Skinnable::getSkin,
                        (feature, skin) -> feature.setSkin(skin.orElse(null)), Optional.empty()))
                .andThen(copyEquipment(what, character, created))
                .andThen(copy(what, "glow color", character, created, Glowing.class, Glowing::getGlowColor,
                        (feature, color) -> feature.setGlowColor(color.orElse(null)), Optional.empty()))
                .andThen(copy(what, "look range", character, created, LookAtPlayers.class, LookAtPlayers::getLookRange,
                        LookAtPlayers::setLookRange, 0d))
                .andThen(copy(what, "scale", character, created, Scale.class, Scale::getScale, Scale::setScale, 1d))
                .andThen(copy(what, "invulnerability", character, created, Invulnerability.class,
                        Invulnerability::isInvulnerable, Invulnerability::setInvulnerable, true))
                .andThen(copy(what, "collision", character, created, Collision.class, Collision::isCollidable,
                        Collision::setCollidable, false))
                .andThen(copy(what, "tab list entry", character, created, TabList.class, TabList::isListed,
                        TabList::setListed, false))
                .andThen(copy(what, "click actions", character, created, ClickActions.class,
                        ClickActions::getClickActions, ClickActions::setClickActions, Map.of()))
                .andThen(created.setSpawned(character.isSpawned()))
                .tap(ignored -> report.expectEqual(character.isSpawned(), created.isSpawned(), what + ": spawned"))
                .andThen(copyPersistence(what, character, created)));
    }

    /**
     * Creates the character, with a part of its ID in the name if the target needs unique ones and it is taken.
     */
    private Effect<Character> create(final Character character) {
        final var name = name(character);
        final var id = clean(character.getId());
        return create(character, name).map(Optional::of)
                .recover(IllegalArgumentException.class, taken -> Optional.empty())
                .flatMap(created -> created.map(Effect::succeed).orElseGet(() ->
                        create(character, name + "-" + id.substring(0, Math.min(id.length(), 8)))));
    }

    private Effect<Character> create(final Character character, final String name) {
        return target.createCharacter(name, character.getLocation(), character.getType());
    }

    private Effect<?> copyViewers(final String what, final Character character, final Character created) {
        final var viewers = character.getFeature(Viewers.class).filter(feature -> !feature.isVisibleByDefault());
        final var feature = created.getFeature(Viewers.class);
        if (viewers.isEmpty() || feature.isEmpty()) return Effect.succeed(true);
        final var players = viewers.get().getViewers();
        return Effect.defer(() -> Effect.all(players.stream().map(feature.get()::addViewer).toList()))
                .tap(ignored -> report.expect(
                        feature.get().getViewers().containsAll(players), what + ": not all viewers were copied"
                ));
    }

    private Effect<?> copyEquipment(final String what, final Character character, final Character created) {
        final var equipment = character.getFeature(Equipment.class);
        if (equipment.isEmpty()) return Effect.succeed(true);
        Effect<?> copy = Effect.succeed(true);
        for (final var slot : EquipmentSlot.values()) {
            final var item = equipment.get().getItem(slot);
            if (!item.isEmpty())
                copy = copy.andThen(copy(what, "item in the slot " + slot, character, created, Equipment.class,
                        feature -> feature.getItem(slot), (feature, value) -> feature.setItem(slot, value), null));
        }
        return copy;
    }

    private Effect<?> copyPersistence(final String what, final Character character, final Character created) {
        final var persistent = character.getFeature(Persistence.class).map(Persistence::isPersistent).orElse(true);
        return created.getFeature(Persistence.class)
                .<Effect<?>>map(target -> target.setPersistent(persistent)
                        .tap(ignored -> report.expectEqual(persistent, target.isPersistent(), what + ": persistence")))
                .orElseGet(() -> Effect.run(() -> savesUnknown.set(true)));
    }

    /**
     * Copies a value of a feature.
     *
     * @param usual the value that is not worth a warning if the target does not have the feature, or {@code null} if
     *              every value is
     */
    private <F extends Feature, T> Effect<?> copy(
            final String what, final String name, final Character character, final Character created,
            final Class<F> type, final Function<F, T> getter, final BiFunction<F, T, Effect<Boolean>> setter,
            @Nullable final Object usual
    ) {
        final var value = character.getFeature(type).map(getter);
        if (value.isEmpty()) return Effect.succeed(true);
        final var feature = created.getFeature(type);
        if (feature.isEmpty()) return Effect.run(() -> {
            if (!value.get().equals(usual))
                report.warn(what + ": not converted because the target has none: " + name);
        });
        return Effect.defer(() -> setter.apply(feature.get(), value.get()))
                .tap(ignored -> report.expectEqual(value.get(), getter.apply(feature.get()), what + ": " + name))
                .recover(UnsupportedOperationException.class, e -> {
                    report.warn(what + ": could not convert: " + name + " (" + e.getMessage() + ")");
                    return true;
                });
    }
}
