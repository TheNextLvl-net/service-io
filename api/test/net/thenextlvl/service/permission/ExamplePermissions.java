package net.thenextlvl.service.permission;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The least a permission provider has to implement.
 */
record ExamplePermissions(Plugin plugin, Map<UUID, Map<String, Boolean>> permissions) implements PermissionController {
    ExamplePermissions(final Plugin plugin) {
        this(plugin, new ConcurrentHashMap<>());
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Example";
    }

    @Override
    public User getUser(final UUID player) {
        return new ExampleUser(permissions, player);
    }

    private record ExampleUser(Map<UUID, Map<String, Boolean>> permissions, UUID uuid) implements User {
        @Override
        public UUID getUniqueId() {
            return uuid;
        }

        @Override
        public Optional<World> getWorld() {
            return Optional.empty();
        }

        @Override
        public User in(final World world) {
            return this;
        }

        @Override
        public Effect<TriState> checkPermission(final String permission) {
            return getPermissions().map(set -> TriState.byBoolean(set.get(permission)));
        }

        @Override
        public Effect<Map<String, Boolean>> getPermissions() {
            return Effect.of(() -> Map.copyOf(permissions.getOrDefault(uuid, Map.of())));
        }

        @Override
        public Effect<Boolean> setPermission(final String permission, final boolean value) {
            return Effect.of(() -> !Boolean.valueOf(value).equals(
                    permissions.computeIfAbsent(uuid, ignored -> new ConcurrentHashMap<>()).put(permission, value)
            ));
        }

        @Override
        public Effect<Boolean> removePermission(final String permission) {
            return Effect.of(
                    () -> permissions.getOrDefault(uuid, new ConcurrentHashMap<>()).remove(permission) != null
            );
        }
    }
}
