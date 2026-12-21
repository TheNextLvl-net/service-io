package net.thenextlvl.service.providers.groupmanager;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.group.Group;
import net.thenextlvl.service.group.GroupController;
import net.thenextlvl.service.group.GroupHolder;
import org.anjocaido.groupmanager.GroupManager;
import org.anjocaido.groupmanager.dataholder.WorldDataHolder;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@NullMarked
public final class GroupManagerGroupController implements GroupController {
    private final GroupManager groupManager = JavaPlugin.getPlugin(GroupManager.class);

    @Override
    public Effect<Group> createGroup(final String name) {
        return Effect.of(() -> createGroup(groupManager.getWorldsHolder().getDefaultWorld(), name));
    }

    @Override
    public Effect<Group> createGroup(final String name, @Nullable final World world) {
        if (world == null) return createGroup(name);
        return Effect.of(() -> createGroup(groupManager.getWorldsHolder().getWorldData(world.getName()), name));
    }

    private @Nullable Group createGroup(@Nullable final WorldDataHolder holder, final String name) {
        if (holder == null) return null;
        final var group = holder.createGroup(name);
        return group != null ? new GroupManagerGroup(group) : null;
    }

    @Override
    public Effect<Group> loadGroup(final String name) {
        return Effect.of(() -> getGroup(name).orElse(null));
    }

    @Override
    public Effect<Group> loadGroup(final String name, @Nullable final World world) {
        return Effect.of(() -> getGroup(name, world).orElse(null));
    }

    @Override
    public Effect<GroupHolder> loadGroupHolder(final OfflinePlayer player) {
        return loadGroupHolder(player, null);
    }

    @Override
    public Effect<GroupHolder> loadGroupHolder(final OfflinePlayer player, @Nullable final World world) {
        return Effect.of(() -> getGroupHolder(player, world).orElse(null));
    }

    @Override
    public Effect<@Unmodifiable Set<Group>> loadGroups() {
        return loadGroups(null);
    }

    @Override
    public Effect<Set<Group>> loadGroups(@Nullable final World world) {
        return Effect.of(() -> getGroups(world));
    }

    @Override
    public Effect<Boolean> deleteGroup(final String name) {
        return Effect.of(() -> {
            final var holder = groupManager.getWorldsHolder().getDefaultWorld();
            if (holder != null && holder.groupExists(name)) return holder.removeGroup(name);
            return GroupManager.getGlobalGroups().removeGroup(name);
        });
    }

    @Override
    public Effect<Boolean> deleteGroup(final String name, final World world) {
        return Effect.of(() -> {
            final var holder = groupManager.getWorldsHolder().getWorldData(world.getName());
            return holder != null && holder.removeGroup(name);
        });
    }

    @Override
    public Optional<Group> getGroup(final String name) {
        return Optional.ofNullable(groupManager.getWorldsHolder().getDefaultWorld())
                .map(holder -> holder.getGroup(name))
                .or(() -> Optional.ofNullable(GroupManager.getGlobalGroups().getGroup(name)))
                .map(GroupManagerGroup::new);
    }

    @Override
    public Optional<Group> getGroup(final String name, @Nullable final World world) {
        if (world == null) return getGroup(name);
        return Optional.ofNullable(groupManager.getWorldsHolder().getWorldData(world.getName()))
                .map(holder1 -> holder1.getGroup(name))
                .map(GroupManagerGroup::new);
    }

    @Override
    public Optional<GroupHolder> getGroupHolder(final OfflinePlayer player) {
        return getGroupHolder(player, null);
    }

    @Override
    public Optional<GroupHolder> getGroupHolder(final OfflinePlayer player, @Nullable final World world) {
        final var holder = world != null
                ? groupManager.getWorldsHolder().getWorldData(world.getName())
                : groupManager.getWorldsHolder().getDefaultWorld();
        return getHolder(holder, player.getUniqueId(), player.getName());
    }

    @Override
    public Set<Group> getGroups() {
        return Stream.concat(
                GroupManager.getGlobalGroups().getGroups().values().stream().map(GroupManagerGroup::new),
                groupManager.getServer().getWorlds().stream().<Group>mapMulti((world, consumer) -> getGroups(world).forEach(consumer))
        ).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Set<Group> getGroups(@Nullable final World world) {
        if (world == null) return getGroups();
        final var holder = groupManager.getWorldsHolder().getWorldData(world.getName());
        if (holder == null) return Set.of();
        return holder.getGroups().values().stream()
                .map(GroupManagerGroup::new)
                .collect(Collectors.toUnmodifiableSet());
    }

    private Optional<GroupHolder> getHolder(@Nullable final WorldDataHolder holder, final UUID uuid, @Nullable final String name) {
        if (holder == null) return Optional.empty();
        final var user = name != null ? holder.getUser(uuid.toString(), name) : holder.getUser(uuid.toString());
        if (user == null) return Optional.empty();
        return Optional.of(new GroupManagerPermissionHolder(user, holder));
    }

    @Override
    public Plugin getPlugin() {
        return groupManager;
    }

    @Override
    public String getName() {
        return "GroupManager Groups";
    }
}
