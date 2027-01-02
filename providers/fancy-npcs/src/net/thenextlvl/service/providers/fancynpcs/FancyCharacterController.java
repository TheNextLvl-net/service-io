package net.thenextlvl.service.providers.fancynpcs;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.data.property.NpcVisibility.ManualNpcVisibility;
import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.minimessage.MiniMessage;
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
import java.util.Optional;
import java.util.UUID;

@NullMarked
public final class FancyCharacterController implements CharacterController {
    private static final UUID NOBODY = new UUID(0, 0);

    private final Plugin plugin;

    public FancyCharacterController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "FancyNpcs";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(FancyNpcsPlugin.get()).filter(type::isInstance).map(type::cast);
    }

    @Override
    public Optional<Character> getCharacter(final String id) {
        return Optional.ofNullable(FancyNpcsPlugin.get().getNpcManager().getNpcById(id))
                .filter(FancyCharacterController::isPlaced).map(FancyCharacter::new);
    }

    @Override
    public @Unmodifiable List<Character> getCharacters() {
        return FancyNpcsPlugin.get().getNpcManager().getAllNpcs().stream()
                .filter(FancyCharacterController::isPlaced).<Character>map(FancyCharacter::new).toList();
    }

    @Override
    public boolean canCreate(final EntityType type) {
        return type == EntityType.PLAYER || type.isSpawnable();
    }

    /**
     * {@inheritDoc}
     * <p>
     * FancyNpcs loads its NPCs a few seconds after the server started and forgets every other one then, so the character
     * is created once that is done.
     */
    @Override
    public Effect<Character> createCharacter(final String name, final Location location, final EntityType type) {
        final var target = location.clone();
        return loaded().andThen(Effect.on(PaperEffects.region(target), () -> {
            if (!canCreate(type)) throw new UnsupportedOperationException("FancyNpcs cannot create " + type);
            final var manager = FancyNpcsPlugin.get().getNpcManager();
            if (manager.getNpc(name) != null)
                throw new IllegalArgumentException("There already is an NPC with the name " + name);
            final var data = new NpcData(name, NOBODY, target.clone());
            data.setDisplayName(MiniMessage.miniMessage().escapeTags(name));
            data.setType(type);
            final var npc = FancyNpcsPlugin.get().getNpcAdapter().apply(data);
            npc.setSaveToFile(false);
            manager.registerNpc(npc);
            npc.create();
            return npc;
        })).flatMap(npc -> Effect.on(FancyCharacter.context(), () -> {
            npc.checkAndUpdateVisibilityForAll();
            return new FancyCharacter(npc);
        }));
    }

    @Override
    public Effect<Boolean> deleteCharacter(final Character character) {
        if (!(character instanceof FancyCharacter(final var npc))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(FancyCharacter.context(), () -> {
            final var manager = FancyNpcsPlugin.get().getNpcManager();
            if (manager.getNpcById(npc.getData().getId()) != npc) return false;
            npc.removeForAll();
            manager.removeNpc(npc);
            ManualNpcVisibility.remove(npc);
            return true;
        }));
    }

    private static Effect<Boolean> loaded() {
        return Effect.defer(() -> FancyNpcsPlugin.get().getNpcManager().isLoaded() ? Effect.succeed(true)
                : Effect.sleep(Duration.ofMillis(250)).flatMap(ignored -> loaded()));
    }

    private static boolean isPlaced(final Npc npc) {
        final var location = npc.getData().getLocation();
        return location != null && location.isWorldLoaded() && location.getWorld() != null;
    }
}
