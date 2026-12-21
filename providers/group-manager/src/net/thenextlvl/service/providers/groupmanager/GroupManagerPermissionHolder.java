package net.thenextlvl.service.providers.groupmanager;

import net.kyori.adventure.util.TriState;
import net.thenextlvl.service.group.Group;
import net.thenextlvl.service.group.GroupHolder;
import net.thenextlvl.service.model.MetadataHolder;
import org.anjocaido.groupmanager.data.User;
import org.anjocaido.groupmanager.dataholder.WorldDataHolder;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@NullMarked
public record GroupManagerPermissionHolder(User user, WorldDataHolder holder) implements GroupHolder, MetadataHolder {
    @Override
    public @Unmodifiable Map<String, Boolean> getPermissions() {
        return user().getPermissionList().stream().collect(Collectors.toUnmodifiableMap(
                        permission -> permission, permission -> checkPermission(permission).toBooleanOrElse(false))
        );
    }

    @Override
    public TriState checkPermission(final String permission) {
        return switch (holder().getPermissionsHandler().checkFullUserPermission(user(), permission).resultType) {
            case FOUND -> TriState.TRUE;
            case NEGATION, EXCEPTION -> TriState.FALSE;
            default -> TriState.NOT_SET;
        };
    }

    @Override
    public boolean addPermission(final String permission) {
        return setPermission(permission, true);
    }

    @Override
    public boolean removePermission(final String permission) {
        final var granted = user().removePermission(permission);
        final var denied = user().removePermission("-" + permission);
        return granted || denied;
    }

    @Override
    public boolean setPermission(final String permission, final boolean value) {
        final var state = checkPermission(permission).toBoolean();
        if (state != null && state.equals(value)) return false;
        user().removePermission(value ? "-" + permission : permission);
        user().addPermission(!value ? "-" + permission : permission);
        return true;
    }

    @Override
    public <T> Optional<T> getInfoNode(final String key, final Function<@Nullable String, @Nullable T> mapper) {
        return Optional.ofNullable(mapper.apply(user().getVariables().getVarString(key)));
    }

    @Override
    public boolean removeInfoNode(final String key) {
        if (!hasInfoNode(key)) return false;
        user().getVariables().removeVar(key);
        return true;
    }

    @Override
    public boolean setInfoNode(final String key, final String value) {
        user().getVariables().addVar(key, value);
        return true;
    }

    @Override
    public boolean hasInfoNode(final String key) {
        return user().getVariables().hasVar(key);
    }

    @Override
    public @Unmodifiable Set<Group> getGroups() {
        return holder.getGroups().values().stream()
                .filter(group -> inGroup(group.getName()))
                .map(GroupManagerGroup::new)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public String getPrimaryGroup() {
        return user().getGroupName();
    }

    @Override
    public boolean addGroup(final Group group) {
        if (!(group instanceof GroupManagerGroup(final var managerGroup)))
            return addGroup(group.getName());
        return user().addSubGroup(managerGroup);
    }

    @Override
    public boolean addGroup(final String name) {
        final var group = holder().getGroup(name);
        return group != null && user().addSubGroup(group);
    }

    @Override
    public boolean inGroup(final Group group) {
        return inGroup(group.getName());
    }

    @Override
    public boolean inGroup(final String name) {
        final var handler = holder().getPermissionsHandler();
        if (handler.hasGroupInInheritance(user().getGroup(), name)) return true;
        return user().subGroupListCopy().stream().anyMatch(group -> handler.hasGroupInInheritance(group, name));
    }

    @Override
    public boolean removeGroup(final Group group) {
        if (!(group instanceof GroupManagerGroup(final var managerGroup)))
            return removeGroup(group.getName());
        return user().removeSubGroup(managerGroup);
    }

    @Override
    public boolean removeGroup(final String name) {
        final var group = holder().getGroup(name);
        return group != null && user().removeSubGroup(group);
    }

    @Override
    public boolean setPrimaryGroup(final Group group) {
        if (!(group instanceof GroupManagerGroup(final var managerGroup)))
            return setPrimaryGroup(group.getName());
        user().setGroup(managerGroup, true);
        return true;
    }

    @Override
    public boolean setPrimaryGroup(final String name) {
        final var group = holder().getGroup(name);
        if (group != null) user().setGroup(group, true);
        return group != null;
    }
}
