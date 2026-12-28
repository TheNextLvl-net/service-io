package net.thenextlvl.service.plugin.converter;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.effect.Context;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.EffectRuntime;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.feature.Glowing;
import net.thenextlvl.service.character.feature.Scale;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.plugin.Fakes;
import net.thenextlvl.service.plugin.MemoryCharacters;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CharacterConverterTest {
    private final Plugin plugin = Fakes.plugin("Test", Fakes.server(List.of()));
    private final Location location = new Location(Fakes.world("world"), 1, 2, 3);
    private final MemoryCharacters source = new MemoryCharacters(plugin, false);
    private final MemoryCharacters target = new MemoryCharacters(plugin, true);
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
    void copiesNameScaleSpawnedAndPersistence() {
        final var character = await(source.createCharacter("shop", location));
        await(character.setDisplayName(Component.text("Item Shop!", NamedTextColor.GOLD)));
        await(character.require(Scale.class).setScale(2));
        await(character.require(Persistence.class).setPersistent(true));
        await(character.setSpawned(false));

        final var report = convert();
        assertEquals(List.of(), report.warnings());
        assertEquals(List.of(), report.failures());

        final var converted = target.getCharacter("Item_Shop").orElseThrow();
        assertEquals(character.getDisplayName(), converted.getDisplayName());
        assertEquals(location, converted.getLocation());
        assertEquals(2, converted.require(Scale.class).getScale());
        assertTrue(converted.require(Persistence.class).isPersistent());
        assertFalse(converted.isSpawned());
    }

    @Test
    void doesNotConvertACharacterTwice() {
        await(source.createCharacter("shop", location));
        assertEquals(List.of(), convert().warnings());
        assertEquals(1, convert().warnings().size());
        assertEquals(1, target.getCharacters().size());
    }

    @Test
    void usesTheIdForNamesThatAreTakenOrEmpty() {
        for (final var id : List.of("first", "second", "third"))
            await(source.createCharacter(id, location.clone().add(id.length(), 0, id.charAt(0))));
        await(source.getCharacter("first").orElseThrow().setDisplayName(Component.text("Guard")));
        await(source.getCharacter("second").orElseThrow().setDisplayName(Component.text("Guard")));
        await(source.getCharacter("third").orElseThrow().setDisplayName(Component.text("❤")));

        final var report = convert();
        assertEquals(List.of(), report.failures());
        assertEquals(Set.of("Guard", "Guard-second", "third"),
                target.getCharacters().stream().map(Character::getId).collect(Collectors.toSet()));
    }

    @Test
    void warnsAboutFeaturesTheTargetDoesNotHave() {
        final var character = await(source.createCharacter("shop", location));
        await(source.createCharacter("plain", location.clone().add(1, 0, 0)));
        await(character.require(Glowing.class).setGlowColor(NamedTextColor.RED));

        final var warnings = convert().warnings();
        assertEquals(1, warnings.size(), "only the character that glows is worth a warning");
        assertTrue(warnings.getFirst().contains("glow color"), warnings.getFirst());
    }

    @Test
    void writesNothingIfTheTargetDoesNotHaveAType() {
        await(source.createCharacter("shop", location));
        await(source.createCharacter("pig", location, EntityType.PIG));
        assertEquals(1, convert().blockers().size());
        assertEquals(List.of(), target.getCharacters());
    }

    private ConversionReport convert() {
        final var converter = new CharacterConverter(plugin, source, target);
        await(converter.convert());
        return converter.report();
    }

    private static <T> T await(final Effect<T> effect) {
        return effect.await(Duration.ofSeconds(5));
    }
}
