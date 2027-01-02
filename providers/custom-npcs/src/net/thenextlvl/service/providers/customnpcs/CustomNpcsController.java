package net.thenextlvl.service.providers.customnpcs;

import dev.foxikle.customnpcs.conditions.Selector;
import dev.foxikle.customnpcs.data.Equipment;
import dev.foxikle.customnpcs.data.Settings;
import dev.foxikle.customnpcs.internal.CustomNPCs;
import dev.foxikle.customnpcs.internal.interfaces.InternalNpc;
import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterController;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The NPCs of CustomNPCs. Its API only finds an NPC by its ID, so this uses the plugin itself.
 */
@NullMarked
public final class CustomNpcsController implements CharacterController {
    private final CustomNPCs plugin;
    private final CustomNpcsStorage storage;

    public CustomNpcsController(final Plugin plugin) {
        this.plugin = (CustomNPCs) plugin;
        this.storage = new CustomNpcsStorage(this.plugin);
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "CustomNPCs";
    }

    @Override
    public Optional<Character> getCharacter(final String id) {
        try {
            return getCharacter(UUID.fromString(id));
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public Optional<Character> getCharacter(final Entity entity) {
        return getCharacter(entity.getUniqueId());
    }

    private Optional<Character> getCharacter(final UUID id) {
        return Optional.ofNullable(plugin.getNPCByID(id)).filter(CustomNpcsController::isPlaced).map(this::character);
    }

    @Override
    public @Unmodifiable List<Character> getCharacters() {
        return plugin.getNPCs().stream().filter(CustomNpcsController::isPlaced).map(this::character).toList();
    }

    @Override
    public boolean canCreate(final EntityType type) {
        return type == EntityType.PLAYER;
    }

    /**
     * {@inheritDoc}
     * <p>
     * CustomNPCs only reports clicks on interactive NPCs, so the character is one, but without the text that asks
     * players to click it.
     */
    @Override
    public Effect<Character> createCharacter(final String name, final Location location, final EntityType type) {
        final var target = location.clone();
        return Effect.on(PaperEffects.region(target), () -> {
            if (!canCreate(type)) throw new UnsupportedOperationException("CustomNPCs cannot create " + type);
            final var settings = Settings.DEFAULT.clone();
            settings.setResilient(false);
            settings.setInteractable(true);
            settings.setHideClickableHologram(true);
            settings.setHolograms(CustomNpcCharacter.write(Component.text(name)));
            final var npc = plugin.createNPC(target.getWorld(), target.clone(),
                    new Equipment(null, null, null, null, null, null), settings, UUID.randomUUID(), null,
                    new ArrayList<>(), new ArrayList<>(), Selector.ONE);
            npc.createNPC();
            return character(npc);
        });
    }

    @Override
    public Effect<Boolean> deleteCharacter(final Character character) {
        if (!(character instanceof CustomNpcCharacter(final var ignored, final var npc))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(character.getLocation()), () -> {
            if (plugin.getNPCByID(npc.getUniqueID()) != npc) return false;
            npc.remove();
            plugin.npcs.remove(npc.getUniqueID());
            return true;
        }))
                .flatMap(deleted -> deleted && npc.getSettings().isResilient()
                        ? storage.remove(npc)
                        : Effect.succeed(deleted));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(plugin).filter(type::isInstance).map(type::cast);
    }

    private Character character(final InternalNpc npc) {
        return new CustomNpcCharacter(storage, npc);
    }

    private static boolean isPlaced(final InternalNpc npc) {
        return npc.getSpawnLoc().isWorldLoaded();
    }
}
