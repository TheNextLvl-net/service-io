package net.thenextlvl.service.providers.znpcsplus;

import dev.nonswag.effect.Effect;
import lol.pyr.znpcsplus.api.NpcApiProvider;
import lol.pyr.znpcsplus.api.npc.NpcEntry;
import lol.pyr.znpcsplus.api.npc.NpcType;
import lol.pyr.znpcsplus.util.NpcLocation;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterController;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.Optional;

@NullMarked
public final class ZNpcsPlusController implements CharacterController {
    private final Plugin plugin;

    public ZNpcsPlusController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "ZNPCsPlus";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(NpcApiProvider.get()).filter(type::isInstance).map(type::cast);
    }

    @Override
    public Optional<Character> getCharacter(final String id) {
        return Optional.ofNullable(NpcApiProvider.get().getNpcRegistry().getById(id))
                .filter(ZNpcsPlusController::isPlaced).map(ZNpcCharacter::new);
    }

    @Override
    public @Unmodifiable List<Character> getCharacters() {
        return NpcApiProvider.get().getNpcRegistry().getAll().stream()
                .filter(ZNpcsPlusController::isPlaced).<Character>map(ZNpcCharacter::new).toList();
    }

    @Override
    public boolean canCreate(final EntityType type) {
        return type(type).isPresent();
    }

    @Override
    public Effect<Character> createCharacter(final String name, final Location location, final EntityType type) {
        final var target = location.clone();
        return Effect.on(PaperEffects.region(target), () -> {
            final var npcType = type(type)
                    .orElseThrow(() -> new UnsupportedOperationException("ZNPCsPlus cannot create " + type));
            final var entry = NpcApiProvider.get().getNpcRegistry()
                    .create(name, target.getWorld(), npcType, new NpcLocation(target));
            entry.getNpc().getHologram().addLine(MiniMessage.miniMessage().escapeTags(name));
            entry.setAllowCommandModification(true);
            entry.setProcessed(true);
            return new ZNpcCharacter(entry);
        });
    }

    @Override
    public Effect<Boolean> deleteCharacter(final Character character) {
        if (!(character instanceof ZNpcCharacter(final var entry))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(character.getLocation()), () -> {
            final var registry = NpcApiProvider.get().getNpcRegistry();
            if (registry.getById(entry.getId()) != entry) return false;
            registry.delete(entry.getId());
            return true;
        }));
    }

    private static Optional<NpcType> type(final EntityType type) {
        return type == EntityType.UNKNOWN ? Optional.empty()
                : Optional.ofNullable(NpcApiProvider.get().getNpcTypeRegistry().getByName(type.key().value()));
    }

    private static boolean isPlaced(final NpcEntry entry) {
        return entry.getNpc().getWorld() != null;
    }
}
