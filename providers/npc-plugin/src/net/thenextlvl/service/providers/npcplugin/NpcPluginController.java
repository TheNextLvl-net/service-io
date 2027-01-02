package net.thenextlvl.service.providers.npcplugin;

import de.eisi05.npc.api.NpcApi;
import de.eisi05.npc.api.manager.NpcManager;
import de.eisi05.npc.api.objects.NPC;
import de.eisi05.npc.api.objects.NpcName;
import de.eisi05.npc.api.objects.NpcOption;
import de.eisi05.npc.api.wrapper.objects.WrappedEntitySnapshot;
import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterController;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@NullMarked
public final class NpcPluginController implements CharacterController {
    private final Plugin plugin;

    public NpcPluginController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "NPC-Plugin";
    }

    @Override
    public Optional<Character> getCharacter(final String id) {
        try {
            return NpcManager.fromUUID(UUID.fromString(id))
                    .filter(NpcPluginController::isPlaced)
                    .map(NpcPluginController::character);
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public @Unmodifiable List<Character> getCharacters() {
        return NpcManager.getList().stream()
                .filter(NpcPluginController::isPlaced)
                .map(NpcPluginController::character)
                .toList();
    }

    @Override
    public boolean canCreate(final EntityType type) {
        return type == EntityType.PLAYER || type.isSpawnable();
    }

    /**
     * {@inheritDoc}
     * <p>
     * NPC-Plugin starts its API shortly after the server started, so the character is created once that is done.
     */
    @Override
    public Effect<Character> createCharacter(final String name, final Location location, final EntityType type) {
        final var target = location.clone();
        return started().andThen(Effect.on(PaperEffects.region(target), () -> {
            if (!canCreate(type)) throw new UnsupportedOperationException("NPC-Plugin cannot create " + type);
            final var npc = new NPC(target.clone(), NpcName.of(Component.text(name)));
            if (type != EntityType.PLAYER) npc.setOption(NpcOption.ENTITY, new WrappedEntitySnapshot(type));
            npc.setEnabled(true);
            npc.showNpcToAllPlayers();
            return character(npc);
        }));
    }

    @Override
    public Effect<Boolean> deleteCharacter(final Character character) {
        if (!(character instanceof NpcPluginCharacter(final var npc, final var id))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(character.getLocation()), () -> {
            if (NpcManager.fromUUID(id).orElse(null) != npc) return false;
            npc.delete();
            return true;
        }));
    }

    private static Effect<Boolean> started() {
        return Effect.defer(() -> NpcApi.config != null ? Effect.succeed(true)
                : Effect.sleep(Duration.ofMillis(250)).flatMap(ignored -> started()));
    }

    static Character character(final NPC npc) {
        return new NpcPluginCharacter(npc, Objects.requireNonNull(npc.getUUID()));
    }

    private static boolean isPlaced(final NPC npc) {
        return npc.getUUID() != null && npc.getLocation().isWorldLoaded();
    }
}
