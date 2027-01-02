package net.thenextlvl.service.providers.groupmanager;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.providers.temporary.TemporaryData;
import org.anjocaido.groupmanager.GroupManager;
import org.anjocaido.groupmanager.data.Group;
import org.anjocaido.groupmanager.data.User;
import org.anjocaido.groupmanager.data.Variables;
import org.anjocaido.groupmanager.permissions.AnjoPermissionsHandler;
import org.anjocaido.groupmanager.utils.PermissionCheckResult;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@NullMarked
final class GroupManagerUser extends GroupManagerHolder<User>
        implements net.thenextlvl.service.permission.User, GroupMember, TemporaryData<GroupManagerUser> {
    private static final String EXPIRY = "|";

    private final UUID uuid;

    GroupManagerUser(
            final GroupManagerPermissionController controller, final UUID uuid,
            @Nullable final World world, final boolean permanent
    ) {
        super(controller, world, permanent);
        this.uuid = uuid;
    }

    @Override
    protected Optional<User> find() {
        return controller.data(world).map(data -> {
            final var name = controller.getPlugin().getServer().getOfflinePlayer(uuid).getName();
            return name != null ? data.getUser(uuid.toString(), name) : data.getUser(uuid.toString());
        });
    }

    private static AnjoPermissionsHandler handler(final User user) {
        return user.getDataSource().getPermissionsHandler();
    }

    @Override
    protected Variables variables(final User user) {
        return user.getVariables();
    }

    @Override
    protected PermissionCheckResult check(final User user, final String permission) {
        return handler(user).checkFullUserPermission(user, permission);
    }

    @Override
    protected @Nullable String inherited(final User user, final String variable) {
        if (user.getVariables().hasVar(variable)) return user.getVariables().getVarString(variable);
        final var group = handler(user).nextGroupWithVariable(user.getGroup(), variable);
        return group != null ? group.getVariables().getVarString(variable) : null;
    }

    @Override
    protected void refresh() {
        final var player = controller.getPlugin().getServer().getPlayer(uuid);
        if (player != null) GroupManager.getBukkitPermissions().updatePermissions(player);
    }

    @Override
    public UUID getUniqueId() {
        return uuid;
    }

    @Override
    public GroupManagerUser in(final World world) {
        return new GroupManagerUser(controller, uuid, world, permanent);
    }

    @Override
    public GroupManagerUser permanent() {
        return new GroupManagerUser(controller, uuid, world, true);
    }

    @Override
    public Effect<Set<String>> getTemporary() {
        return read(user -> Stream.concat(
                temporaryPermissions(user), temporaryGroups(user).map(group -> "Group '" + group + "'")
        ).collect(Collectors.toUnmodifiableSet()), Set.of());
    }

    /**
     * Returns the names of the groups that expire, which GroupManager only tells in the form it saves them.
     */
    private static Stream<String> temporaryGroups(final User user) {
        return user.getSaveSubGroupsList().stream()
                .filter(group -> group.contains(EXPIRY))
                .map(group -> group.substring(0, group.lastIndexOf(EXPIRY)));
    }

    @Override
    public Effect<Set<String>> getGroups() {
        return read(user -> {
            final var expiring = permanent
                    ? temporaryGroups(user).collect(Collectors.toUnmodifiableSet())
                    : Set.<String>of();
            return Stream.concat(Stream.of(user.getGroup()), user.subGroupListCopy().stream())
                    .map(Group::getName)
                    .filter(group -> !expiring.contains(group))
                    .collect(Collectors.toUnmodifiableSet());
        }, Set.of());
    }

    @Override
    public Effect<Boolean> inGroup(final String group) {
        return read(
                user -> Stream.concat(Stream.of(user.getGroup()), user.subGroupListCopy().stream())
                        .anyMatch(member -> handler(user).hasGroupInInheritance(member, group)),
                false
        );
    }

    @Override
    public Effect<Boolean> addGroup(final String group) {
        return changePermissions(user -> {
            final var added = user.getDataSource().getGroup(group);
            return added != null
                    && !added.equals(user.getGroup())
                    && !user.containsSubGroup(added)
                    && user.addSubGroup(added);
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * A user of GroupManager always has a primary group. Removing it puts the user into the default group.
     */
    @Override
    public Effect<Boolean> removeGroup(final String group) {
        return changePermissions(user -> {
            final var data = user.getDataSource();
            final var removed = data.getGroup(group);
            if (removed == null) return false;
            if (!removed.equals(user.getGroup())) return user.removeSubGroup(removed);
            if (removed.equals(data.getDefaultGroup())) return false;
            user.setGroup(data.getDefaultGroup());
            return true;
        });
    }

    @Override
    public Effect<Optional<String>> getPrimaryGroup() {
        return read(user -> Optional.of(user.getGroupName()), Optional.empty());
    }

    @Override
    public Effect<Boolean> setPrimaryGroup(final String group) {
        return changePermissions(user -> {
            final var primary = user.getDataSource().getGroup(group);
            if (primary == null || primary.equals(user.getGroup())) return false;
            user.setGroup(primary);
            return true;
        });
    }
}
