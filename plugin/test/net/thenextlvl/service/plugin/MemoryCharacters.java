package net.thenextlvl.service.plugin;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.character.feature.Glowing;
import net.thenextlvl.service.character.feature.Scale;
import net.thenextlvl.service.feature.Persistence;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Characters in memory, which need unique names and can be limited to players that do not glow and stay saved.
 */
public final class MemoryCharacters implements CharacterController {
    private final Map<String, Character> characters = new LinkedHashMap<>();
    private final Plugin plugin;
    private final boolean limited;

    public MemoryCharacters(final Plugin plugin, final boolean limited) {
        this.plugin = plugin;
        this.limited = limited;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Memory";
    }

    @Override
    public Optional<Character> getCharacter(final String id) {
        return Optional.ofNullable(characters.get(id));
    }

    @Override
    public @Unmodifiable List<Character> getCharacters() {
        return List.copyOf(characters.values());
    }

    @Override
    public boolean canCreate(final EntityType type) {
        return !limited || type == EntityType.PLAYER;
    }

    @Override
    public Effect<Character> createCharacter(final String name, final Location location, final EntityType type) {
        return Effect.of(() -> {
            if (!canCreate(type)) throw new UnsupportedOperationException();
            final var character = limited
                    ? new MemoryCharacter(name, location, type)
                    : new GlowingCharacter(name, location, type);
            if (characters.putIfAbsent(name, character) != null) throw new IllegalArgumentException(name);
            return character;
        });
    }

    @Override
    public Effect<Boolean> deleteCharacter(final Character character) {
        return Effect.of(() -> characters.remove(character.getId(), character));
    }

    private static class MemoryCharacter implements Character, Persistence, Scale {
        private final String id;
        private final EntityType type;
        private Component displayName;
        private Location location;
        private boolean spawned = true;
        private boolean persistent;
        private double scale = 1;

        private MemoryCharacter(final String name, final Location location, final EntityType type) {
            this.id = name;
            this.type = type;
            this.displayName = Component.text(name);
            this.location = location.clone();
        }

        protected static <T> Effect<Boolean> set(final Supplier<T> getter, final Consumer<T> setter, final T value) {
            return Effect.of(() -> {
                final var before = getter.get();
                setter.accept(value);
                return !Objects.equals(before, value);
            });
        }

        @Override
        public String getId() {
            return id;
        }

        @Override
        public EntityType getType() {
            return type;
        }

        @Override
        public Component getDisplayName() {
            return displayName;
        }

        @Override
        public Effect<Boolean> setDisplayName(final Component name) {
            return set(this::getDisplayName, value -> displayName = value, name);
        }

        @Override
        public Location getLocation() {
            return location.clone();
        }

        @Override
        public Effect<Boolean> teleport(final Location location) {
            return set(this::getLocation, value -> this.location = value, location.clone());
        }

        @Override
        public boolean isSpawned() {
            return spawned;
        }

        @Override
        public Effect<Boolean> setSpawned(final boolean spawned) {
            return set(this::isSpawned, value -> this.spawned = value, spawned);
        }

        @Override
        public boolean canSee(final Player player) {
            return true;
        }

        @Override
        public boolean isPersistent() {
            return persistent;
        }

        @Override
        public Effect<Boolean> setPersistent(final boolean persistent) {
            return set(this::isPersistent, value -> this.persistent = value, persistent);
        }

        @Override
        public double getScale() {
            return scale;
        }

        @Override
        public Effect<Boolean> setScale(final double scale) {
            return set(this::getScale, value -> this.scale = value, scale);
        }
    }

    private static final class GlowingCharacter extends MemoryCharacter implements Glowing {
        private @Nullable NamedTextColor color;

        private GlowingCharacter(final String name, final Location location, final EntityType type) {
            super(name, location, type);
        }

        @Override
        public Optional<NamedTextColor> getGlowColor() {
            return Optional.ofNullable(color);
        }

        @Override
        public Effect<Boolean> setGlowColor(@Nullable final NamedTextColor color) {
            return set(() -> this.color, value -> this.color = value, color);
        }
    }
}
