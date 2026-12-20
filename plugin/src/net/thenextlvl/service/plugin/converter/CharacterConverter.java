package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Context;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterCapability;
import net.thenextlvl.service.character.CharacterController;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.List;

final class CharacterConverter extends Converter<CharacterController> {
    public CharacterConverter(final Plugin plugin, final CharacterController source, final CharacterController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return Effect.sync(this::pending).flatMap(pending -> isolateAll(pending,
                character -> "character '" + character.getName() + "'",
                character -> Effect.on(context(character), () -> convert(character))));
    }

    private List<Character> pending() {
        final var characters = source.getCharacters().toList();
        if (!target.hasCapability(CharacterCapability.NON_PLAYER_ENTITIES)) characters.stream()
                .filter(character -> character.getType() != EntityType.PLAYER)
                .forEach(character -> report.block("Character '" + character.getName() + "' is a "
                        + character.getType().key().asString() + ", but the target only supports player characters"));
        if (report.isBlocked()) return List.of();

        return characters.stream().filter(character -> {
            if (target.getCharacter(character.getName()).isEmpty()) return true;
            report.warn("Character '" + character.getName() + "' already exists in the target and was not converted");
            return false;
        }).toList();
    }

    private static Context context(final Character character) {
        return character.getLocation().map(PaperEffects::region).orElseGet(PaperEffects::global);
    }

    private @Nullable Void convert(final Character character) {
        final var created = target.createCharacter(character.getName(), character.getType());
        final var name = "Character '" + character.getName() + "': ";
        copy(name + "display name", character.getDisplayName(), created::setDisplayName, created::getDisplayName);
        copy(name + "display range", character.getDisplayRange(), created::setDisplayRange, created::getDisplayRange);
        copy(name + "invulnerability", character.isInvulnerable(), created::setInvulnerable, created::isInvulnerable);
        copy(name + "collision", character.isCollidable(), created::setCollidable, created::isCollidable);
        copy(name + "persistence", character.isPersistent(), created::setPersistent, created::isPersistent);
        copy(name + "tab list visibility", character.isTablistEntryHidden(), created::setTablistEntryHidden, created::isTablistEntryHidden);
        copy(name + "default visibility", character.isVisibleByDefault(), created::setVisibleByDefault, created::isVisibleByDefault);
        character.getLocation().ifPresent(location ->
                report.expect(created.spawn(location), name + "could not be spawned at its location"));
        created.addViewers(character.getViewers());
        report.expect(created.getViewers().containsAll(character.getViewers()), name + "not all viewers were copied");
        return null;
    }
}
