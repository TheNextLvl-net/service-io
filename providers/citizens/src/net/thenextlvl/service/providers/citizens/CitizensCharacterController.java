package net.thenextlvl.service.providers.citizens;

import dev.nonswag.effect.Effect;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.npc.NPCRegistry;
import net.citizensnpcs.api.trait.trait.MobType;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterController;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

@NullMarked
public final class CitizensCharacterController implements CharacterController {
    private final Plugin plugin;

    public CitizensCharacterController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Citizens";
    }

    @Override
    public Optional<Character> getCharacter(final String id) {
        try {
            return Optional.ofNullable(CitizensAPI.getNPCRegistry().getByUniqueIdGlobal(UUID.fromString(id)))
                    .filter(CitizensCharacterController::isPlaced).map(CitizensCharacter::new);
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<Character> getCharacter(final Entity entity) {
        return registries()
                .map(registry -> registry.getNPC(entity))
                .filter(Objects::nonNull)
                .findFirst()
                .map(CitizensCharacter::new);
    }

    @Override
    public @Unmodifiable List<Character> getCharacters() {
        return registries().flatMap(registry -> StreamSupport.stream(registry.spliterator(), false))
                .filter(CitizensCharacterController::isPlaced).<Character>map(CitizensCharacter::new).toList();
    }

    @Override
    public boolean canCreate(final EntityType type) {
        return type == EntityType.PLAYER || type.isSpawnable();
    }

    @Override
    public Effect<Character> createCharacter(final String name, final Location location, final EntityType type) {
        final var target = location.clone();
        return Effect.on(PaperEffects.region(target), () -> {
            if (!canCreate(type)) throw new UnsupportedOperationException("Citizens cannot create " + type);
            final var npc = CitizensAPI.getNPCRegistry().createNPC(type, name);
            npc.getOrAddTrait(MobType.class).setType(type);
            npc.data().set(NPC.Metadata.SHOULD_SAVE, false);
            npc.spawn(target);
            return new CitizensCharacter(npc);
        });
    }

    @Override
    public Effect<Boolean> deleteCharacter(final Character character) {
        if (!(character instanceof CitizensCharacter(final var npc))) return Effect.succeed(false);
        return Effect.defer(() -> {
            if (npc.getOwningRegistry().getByUniqueId(npc.getUniqueId()) != npc) return Effect.succeed(false);
            return Effect.on(PaperEffects.region(character.getLocation()), () -> {
                npc.destroy();
                return true;
            });
        });
    }

    private static Stream<NPCRegistry> registries() {
        return StreamSupport.stream(CitizensAPI.getNPCRegistries().spliterator(), false);
    }

    /**
     * Checks whether an NPC was ever spawned and its world is loaded.
     */
    private static boolean isPlaced(final NPC npc) {
        final var location = CitizensCharacter.location(npc);
        return location != null && location.isWorldLoaded();
    }
}
