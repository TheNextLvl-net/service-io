package net.thenextlvl.service.providers.groupmanager;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.permission.feature.GroupManagement;
import org.anjocaido.groupmanager.GroupManager;
import org.anjocaido.groupmanager.dataholder.WorldDataHolder;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@NullMarked
public final class GroupManagerPermissionController implements PermissionController, GroupManagement {
    private final GroupManager groupManager = JavaPlugin.getPlugin(GroupManager.class);

    /**
     * Returns the users and groups of a world, or of GroupManager's default world.
     */
    Optional<WorldDataHolder> data(@Nullable final World world) {
        final var worlds = groupManager.getWorldsHolder();
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        return Optional.ofNullable(world != null ? worlds.getWorldData(world.getName()) : worlds.getDefaultWorld());
    }

    /**
     * Runs a change while GroupManager does not save. During a save, it counts as not loaded, and then neither gives
     * online players their new permissions nor saves the change afterward.
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> change(final BooleanSupplier change) {
        return Effect.sync(() -> {
            final var lock = groupManager.getSaveLock();
            lock.lock();
            try {
                return change.getAsBoolean();
            } finally {
                lock.unlock();
            }
        });
    }

    @Override
    public Plugin getPlugin() {
        return groupManager;
    }

    @Override
    public String getName() {
        return "GroupManager";
    }

    @Override
    public User getUser(final UUID player) {
        return new GroupManagerUser(this, player, null, false);
    }

    @Override
    public Group getGroup(final String name) {
        return new GroupManagerGroup(this, name, null, false);
    }

    @Override
    public Effect<Set<Group>> getGroups() {
        return Effect.of(() -> Stream.concat(
                GroupManager.getGlobalGroups().getGroups().values().stream().map(group -> getGroup(group.getName())),
                groupManager.getServer().getWorlds().stream().flatMap(world -> data(world).stream()
                        .flatMap(data -> data.getGroupList().stream())
                        .map(group -> getGroup(group.getName()).in(world)))
        ).collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Effect<Boolean> createGroup(final Group group) {
        return change(() -> data(group.getWorld().orElse(null))
                .filter(data -> !data.groupExists(group.getName()))
                .map(data -> data.createGroup(group.getName()))
                .isPresent());
    }

    @Override
    public Effect<Boolean> deleteGroup(final Group group) {
        return change(() -> {
            final var world = group.getWorld().orElse(null);
            final var data = data(world).filter(holder -> holder.groupExists(group.getName()));
            if (data.isPresent()) return data.get().removeGroup(group.getName());
            return world == null && GroupManager.getGlobalGroups().removeGroup(group.getName());
        });
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(groupManager) ? Optional.of(type.cast(groupManager)) : Optional.empty();
    }
}
