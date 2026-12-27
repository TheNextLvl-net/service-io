package net.thenextlvl.service.providers.luckperms;

import net.luckperms.api.model.user.User;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.permission.feature.GroupMember;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@NullMarked
final class LuckPermsUser extends LuckPermsHolder<User> implements net.thenextlvl.service.permission.User, GroupMember {
    private final UUID uuid;

    LuckPermsUser(final LuckPermsPermissionController controller, final UUID uuid, @Nullable final World world) {
        super(controller, world);
        this.uuid = uuid;
    }

    @Override
    protected Object key() {
        return uuid;
    }

    /**
     * {@inheritDoc}
     * <p>
     * The user manager records each lookup to keep the user in memory, which threads that check permissions at the same
     * time contend for. Users of online players stay in memory anyway, so they are looked up without it.
     */
    @Override
    protected Optional<User> cached() {
        final var player = controller.getPlugin().getServer().getPlayer(uuid);
        if (player != null) try {
            return Optional.of(controller.players().getUser(player));
        } catch (final IllegalStateException ignored) {
            return Optional.empty();
        }
        return Optional.ofNullable(luckPerms.getUserManager().getUser(uuid));
    }

    @Override
    protected Effect<Optional<User>> load() {
        return Effect.fromFuture(() -> luckPerms.getUserManager().loadUser(uuid)).map(Optional::of);
    }

    @Override
    protected Effect<?> save(final User user) {
        return Effect.fromFuture(() -> luckPerms.getUserManager().saveUser(user));
    }

    @Override
    public UUID getUniqueId() {
        return uuid;
    }

    @Override
    public LuckPermsUser in(final World world) {
        return new LuckPermsUser(controller, uuid, world);
    }

    @Override
    public Effect<Set<String>> getGroups() {
        return read(this::groups).map(groups -> groups.orElseGet(Set::of));
    }

    /**
     * {@inheritDoc}
     * <p>
     * LuckPerms keeps all inherited groups among the resolved permissions, which is much faster than collecting them. They
     * are not checked like a permission, because a wildcard would grant every group.
     */
    @Override
    public Effect<Boolean> inGroup(final String group) {
        final var key = "group." + group.toLowerCase(Locale.ROOT);
        return read(user -> user.getCachedData().getPermissionData(options(user)).getPermissionMap().getOrDefault(key, false))
                .map(inGroup -> inGroup.orElse(false));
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
        return read(User::getPrimaryGroup);
    }

    /**
     * {@inheritDoc}
     * <p>
     * LuckPerms only uses the stored primary group if {@code primary-group-calculation} is {@code stored}. Otherwise, the
     * change is undone, so that it neither shows up later nor names a group that no longer exists.
     */
    @Override
    public Effect<Boolean> setPrimaryGroup(final String group) {
        return change(user -> {
            final var before = user.getPrimaryGroup();
            if (group.equalsIgnoreCase(before) || !user.setPrimaryGroup(group).wasSuccessful()) return false;
            if (group.equalsIgnoreCase(user.getPrimaryGroup())) return true;
            user.setPrimaryGroup(before);
            return false;
        });
    }
}
