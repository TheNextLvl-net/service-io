package net.thenextlvl.service.providers.luckperms;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.context.ImmutableContextSet;
import net.luckperms.api.query.QueryOptions;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.group.Group;
import net.thenextlvl.service.group.GroupController;
import net.thenextlvl.service.group.GroupHolder;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@NullMarked
public final class LuckPermsGroupController implements GroupController {
    private final LuckPerms luckPerms = LuckPermsProvider.get();
    private final Plugin plugin;

    public LuckPermsGroupController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Effect<Group> createGroup(final String name) {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().createAndLoadGroup(name))
                .map(group -> new LuckPermsGroup(group, group.getQueryOptions(), null));
    }

    @Override
    public Effect<Group> createGroup(final String name, final World world) {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().createAndLoadGroup(name)).map(group -> {
            final var context = QueryOptions.contextual(ImmutableContextSet.of("world", world.getName()));
            return new LuckPermsGroup(group, context, null);
        });
    }

    @Override
    public Effect<Group> loadGroup(final String name) {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().loadGroup(name)).map(optional ->
                optional.<Group>map(group -> new LuckPermsGroup(group, group.getQueryOptions(), null))
                        .orElse(null));
    }

    @Override
    public Effect<Group> loadGroup(final String name, final World world) {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().loadGroup(name)).map(optional -> optional.<Group>map(group -> {
            final var context = QueryOptions.contextual(ImmutableContextSet.of("world", world.getName()));
            return new LuckPermsGroup(group, context, world);
        }).orElse(null));
    }

    @Override
    public Effect<GroupHolder> loadGroupHolder(final OfflinePlayer player) {
        return Effect.fromFuture(() -> luckPerms.getUserManager().loadUser(player.getUniqueId(), player.getName())).map(user ->
                new LuckPermsPermissionHolder(user, QueryOptions.defaultContextualOptions()));
    }

    @Override
    public Effect<GroupHolder> loadGroupHolder(final OfflinePlayer player, final World world) {
        return Effect.fromFuture(() -> luckPerms.getUserManager().loadUser(player.getUniqueId(), player.getName())).map(user -> {
            final var options = QueryOptions.contextual(ImmutableContextSet.of("world", world.getName()));
            return new LuckPermsPermissionHolder(user, options);
        });
    }

    @Override
    public Effect<Set<Group>> loadGroups() {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().loadAllGroups()).map(unused -> getGroups());
    }

    @Override
    public Effect<Set<Group>> loadGroups(final World world) {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().loadAllGroups()).map(unused -> getGroups(world));
    }

    @Override
    public Effect<Boolean> deleteGroup(final Group group) {
        if (!(group instanceof final LuckPermsGroup luckPermsGroup)) return deleteGroup(group.getName());
        return Effect.fromFuture(() -> luckPerms.getGroupManager().deleteGroup(luckPermsGroup.group())).map(none -> true);
    }

    @Override
    public Effect<Boolean> deleteGroup(final String name) {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().loadGroup(name)).flatMap(optional -> optional
                .map(group -> Effect.fromFuture(() -> luckPerms.getGroupManager().deleteGroup(group)).map(none -> true))
                .orElseGet(() -> Effect.succeed(false)));
    }

    @Override
    public Effect<Boolean> deleteGroup(final String name, final World world) {
        return deleteGroup(name);
    }

    @Override
    public Optional<Group> getGroup(final String name) {
        return Optional.ofNullable(luckPerms.getGroupManager().getGroup(name)).map(group ->
                new LuckPermsGroup(group, group.getQueryOptions(), null));
    }

    @Override
    public Optional<Group> getGroup(final String name, final World world) {
        return Optional.ofNullable(luckPerms.getGroupManager().getGroup(name)).map(group -> {
            final var context = QueryOptions.contextual(ImmutableContextSet.of("world", world.getName()));
            return new LuckPermsGroup(group, context, null);
        });
    }

    @Override
    public Optional<GroupHolder> getGroupHolder(final OfflinePlayer player) {
        return Optional.ofNullable(luckPerms.getUserManager().getUser(player.getUniqueId())).map(user ->
                new LuckPermsPermissionHolder(user, QueryOptions.defaultContextualOptions()));
    }

    @Override
    public Optional<GroupHolder> getGroupHolder(final OfflinePlayer player, final World world) {
        return Optional.ofNullable(luckPerms.getUserManager().getUser(player.getUniqueId())).map(user -> {
            final var context = QueryOptions.contextual(ImmutableContextSet.of("world", world.getName()));
            return new LuckPermsPermissionHolder(user, context);
        });
    }

    @Override
    public Set<Group> getGroups() {
        return luckPerms.getGroupManager().getLoadedGroups().stream()
                .map(group -> new LuckPermsGroup(group, group.getQueryOptions(), null))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Set<Group> getGroups(final World world) {
        final var context = QueryOptions.contextual(ImmutableContextSet.of("world", world.getName()));
        return luckPerms.getGroupManager().getLoadedGroups().stream()
                .map(group -> new LuckPermsGroup(group, context, world))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "LuckPerms Groups";
    }
}
