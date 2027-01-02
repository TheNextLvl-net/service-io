package net.thenextlvl.service.plugin;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.permission.feature.GroupManagement;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Inheritance;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.Prefixes;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Permissions in memory, separate for each world and without a world, where only prefixes are inherited.
 */
public final class MemoryPermissions implements PermissionController, GroupManagement {
    private final Map<String, Map<@Nullable World, Data>> holders = new HashMap<>();
    private final Set<String> groups = new LinkedHashSet<>();
    private final Plugin plugin;

    public MemoryPermissions(final Plugin plugin) {
        this.plugin = plugin;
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
    public User getUser(final UUID player) {
        return new MemoryUser(player, null);
    }

    @Override
    public Group getGroup(final String name) {
        return new MemoryGroup(name, null);
    }

    @Override
    public Effect<Set<Group>> getGroups() {
        return Effect.of(() -> groups.stream().map(this::getGroup).collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Effect<Boolean> createGroup(final Group group) {
        return Effect.of(() -> groups.add(group.getName()));
    }

    @Override
    public Effect<Boolean> deleteGroup(final Group group) {
        return Effect.of(() -> groups.remove(group.getName()));
    }

    private static final class Data {
        private final Map<String, Boolean> permissions = new HashMap<>();
        private final Map<String, String> metadata = new HashMap<>();
        private final Set<String> groups = new LinkedHashSet<>();
    }

    private abstract class Holder implements PermissionHolder, Prefixes, Metadata {
        protected final String id;
        protected final @Nullable World world;

        private Holder(final String id, @Nullable final World world) {
            this.id = id;
            this.world = world;
        }

        protected final Data data() {
            return holders.computeIfAbsent(id, ignored -> new HashMap<>())
                    .computeIfAbsent(world, ignored -> new Data());
        }

        private Optional<String> applied(final String key) {
            final var data = data();
            return Optional.ofNullable(data.metadata.get(key)).or(() -> data.groups.stream()
                    .map(MemoryPermissions.this::getGroup)
                    .flatMap(group -> ((MemoryGroup) group).applied(key).stream())
                    .findFirst());
        }

        private Effect<Boolean> set(final String key, @Nullable final String value) {
            return Effect.of(() -> !Objects.equals(
                    value == null ? data().metadata.remove(key) : data().metadata.put(key, value), value
            ));
        }

        protected final Effect<Boolean> join(final String group) {
            return Effect.of(() -> groups.contains(group) && data().groups.add(group));
        }

        protected final Effect<Boolean> leave(final String group) {
            return Effect.of(() -> data().groups.remove(group));
        }

        @Override
        public Optional<World> getWorld() {
            return Optional.ofNullable(world);
        }

        @Override
        public Effect<TriState> checkPermission(final String permission) {
            return Effect.of(() -> TriState.byBoolean(data().permissions.get(permission)));
        }

        @Override
        public Effect<Map<String, Boolean>> getPermissions() {
            return Effect.of(() -> Map.copyOf(data().permissions));
        }

        @Override
        public Effect<Boolean> setPermission(final String permission, final boolean value) {
            return Effect.of(() -> !Objects.equals(data().permissions.put(permission, value), value));
        }

        @Override
        public Effect<Boolean> removePermission(final String permission) {
            return Effect.of(() -> data().permissions.remove(permission) != null);
        }

        @Override
        public Effect<Optional<String>> getPrefix() {
            return getMetadata("prefix");
        }

        @Override
        public Effect<Boolean> setPrefix(@Nullable final String prefix) {
            return set("prefix", prefix);
        }

        @Override
        public Effect<Optional<String>> getMetadata(final String key) {
            return Effect.of(() -> applied(key));
        }

        @Override
        public Effect<Optional<String>> getSuffix() {
            return getMetadata("suffix");
        }

        @Override
        public Effect<Boolean> setSuffix(@Nullable final String suffix) {
            return set("suffix", suffix);
        }

        @Override
        public Effect<Boolean> setMetadata(final String key, @Nullable final String value) {
            return set(key, value);
        }
    }

    private final class MemoryUser extends Holder implements User, GroupMember {
        private final UUID uuid;

        private MemoryUser(final UUID uuid, @Nullable final World world) {
            super("user " + uuid, world);
            this.uuid = uuid;
        }

        @Override
        public UUID getUniqueId() {
            return uuid;
        }

        @Override
        public User in(final World world) {
            return new MemoryUser(uuid, world);
        }

        @Override
        public Effect<Set<String>> getGroups() {
            return Effect.of(() -> Set.copyOf(data().groups));
        }

        @Override
        public Effect<Boolean> inGroup(final String group) {
            return Effect.of(() -> data().groups.contains(group));
        }

        @Override
        public Effect<Boolean> addGroup(final String group) {
            return join(group);
        }

        @Override
        public Effect<Boolean> removeGroup(final String group) {
            return leave(group);
        }

        @Override
        public Effect<Optional<String>> getPrimaryGroup() {
            return Effect.of(() -> data().groups.stream().findFirst());
        }

        @Override
        public Effect<Boolean> setPrimaryGroup(final String group) {
            return Effect.succeed(false);
        }
    }

    private final class MemoryGroup extends Holder implements Group, Inheritance {
        private final String name;

        private MemoryGroup(final String name, @Nullable final World world) {
            super("group " + name, world);
            this.name = name;
        }

        private Optional<String> applied(final String key) {
            return Optional.ofNullable(data().metadata.get(key));
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Group in(final World world) {
            return new MemoryGroup(name, world);
        }

        @Override
        public Effect<Boolean> exists() {
            return Effect.of(() -> groups.contains(name));
        }

        @Override
        public Effect<Set<String>> getParents() {
            return Effect.of(() -> Set.copyOf(data().groups));
        }

        @Override
        public Effect<Boolean> addParent(final String group) {
            return join(group);
        }

        @Override
        public Effect<Boolean> removeParent(final String group) {
            return leave(group);
        }
    }
}
