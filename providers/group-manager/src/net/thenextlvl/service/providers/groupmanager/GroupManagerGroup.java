package net.thenextlvl.service.providers.groupmanager;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.permission.feature.Inheritance;
import net.thenextlvl.service.providers.temporary.TemporaryData;
import org.anjocaido.groupmanager.GroupManager;
import org.anjocaido.groupmanager.data.Group;
import org.anjocaido.groupmanager.data.Variables;
import org.anjocaido.groupmanager.utils.PermissionCheckResult;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A group of one world. Without a world it is the group of the default world, or else the global group of that name,
 * which users cannot be added to.
 */
@NullMarked
final class GroupManagerGroup extends GroupManagerHolder<Group>
        implements net.thenextlvl.service.permission.Group, Inheritance, TemporaryData<GroupManagerGroup> {
    private final String name;

    GroupManagerGroup(
            final GroupManagerPermissionController controller, final String name,
            @Nullable final World world, final boolean permanent
    ) {
        super(controller, world, permanent);
        this.name = name;
    }

    @Override
    protected Optional<Group> find() {
        final var group = controller.data(world).map(data -> data.getGroup(name));
        return world != null
                ? group
                : group.or(() -> Optional.ofNullable(GroupManager.getGlobalGroups().getGroup(name)));
    }

    @Override
    protected Variables variables(final Group group) {
        return group.getVariables();
    }

    @Override
    protected PermissionCheckResult check(final Group group, final String permission) {
        final var data = group.getDataSource();
        return data != null ? data.getPermissionsHandler().checkGroupPermissionWithInheritance(group, permission)
                : GroupManager.getGlobalGroups().checkPermission(group.getName(), permission);
    }

    @Override
    protected @Nullable String inherited(final Group group, final String variable) {
        final var data = group.getDataSource();
        final var holder = data != null ? data.getPermissionsHandler().nextGroupWithVariable(group, variable) : group;
        return holder != null && holder.getVariables().hasVar(variable)
                ? holder.getVariables().getVarString(variable)
                : null;
    }

    @Override
    protected void refresh() {
        GroupManager.getBukkitPermissions().updateAllPlayers();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public GroupManagerGroup in(final World world) {
        return new GroupManagerGroup(controller, name, world, permanent);
    }

    @Override
    public GroupManagerGroup permanent() {
        return new GroupManagerGroup(controller, name, world, true);
    }

    @Override
    public Effect<Set<String>> getTemporary() {
        return read(group -> temporaryPermissions(group).collect(Collectors.toUnmodifiableSet()), Set.of());
    }

    @Override
    public Effect<Boolean> exists() {
        return read(group -> true, false);
    }

    @Override
    public Effect<Set<String>> getParents() {
        return read(group -> Set.copyOf(group.getInherits()), Set.of());
    }

    @Override
    public Effect<Boolean> addParent(final String group) {
        return changePermissions(holder -> {
            final var data = holder.getDataSource();
            final var parent = data != null ? data.getGroup(group) : null;
            if (parent == null || holder.getInherits().stream().anyMatch(group::equalsIgnoreCase)) return false;
            holder.addInherits(parent);
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeParent(final String group) {
        return changePermissions(holder -> holder.removeInherits(group));
    }
}
