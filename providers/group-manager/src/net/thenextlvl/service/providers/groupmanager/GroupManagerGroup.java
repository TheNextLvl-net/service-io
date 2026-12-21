package net.thenextlvl.service.providers.groupmanager;

import net.kyori.adventure.util.TriState;
import net.thenextlvl.service.group.Group;
import net.thenextlvl.service.model.MetadataHolder;
import org.anjocaido.groupmanager.GroupManager;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.anjocaido.groupmanager.utils.PermissionCheckResult.Type;

@NullMarked
public record GroupManagerGroup(org.anjocaido.groupmanager.data.Group group) implements Group, MetadataHolder {
    @Override
    public Optional<String> getDisplayName() {
        return Optional.empty();
    }

    @Override
    public Optional<String> getPrefix(final int priority) {
        return getInfoNode("prefix");
    }

    @Override
    public @Unmodifiable Map<Integer, String> getPrefixes() {
        return getPrefix().map(prefix -> Map.of(0, prefix)).orElseGet(Map::of);
    }

    @Override
    public Optional<String> getSuffix(final int priority) {
        return getInfoNode("suffix");
    }

    @Override
    public @Unmodifiable Map<Integer, String> getSuffixes() {
        return getSuffix().map(suffix -> Map.of(0, suffix)).orElseGet(Map::of);
    }

    @Override
    public Optional<Integer> getWeight() {
        return Optional.empty();
    }

    @Override
    public String getName() {
        return group().getName();
    }

    @Override
    public Optional<World> getWorld() {
        final var source = group().getDataSource();
        if (source == null) return Optional.empty();
        return Optional.ofNullable(JavaPlugin.getPlugin(GroupManager.class).getServer().getWorld(source.getName()));
    }

    @Override
    public boolean setDisplayName(@Nullable final String displayName) {
        return false;
    }

    @Override
    public boolean setWeight(final int weight) {
        return false;
    }

    @Override
    public boolean setPrefix(@Nullable final String prefix, final int priority) {
        return setInfoNode("prefix", prefix);
    }

    @Override
    public boolean setSuffix(@Nullable final String suffix, final int priority) {
        return setInfoNode("suffix", suffix);
    }

    @Override
    public @Unmodifiable Map<String, Boolean> getPermissions() {
        return group.getPermissionList().stream().collect(Collectors.toUnmodifiableMap(
                        permission -> permission, permission -> checkPermission(permission).toBooleanOrElse(false))
        );
    }

    @Override
    public TriState checkPermission(final String permission) {
        final var source = group().getDataSource();
        final var result = source != null
                ? source.getPermissionsHandler().checkGroupOnlyPermission(group(), permission)
                : GroupManager.getGlobalGroups().checkPermission(group().getName(), permission);
        return switch (result.resultType) {
            case Type.FOUND -> TriState.TRUE;
            case Type.NEGATION, Type.EXCEPTION -> TriState.FALSE;
            default -> TriState.NOT_SET;
        };
    }

    @Override
    public boolean addPermission(final String permission) {
        return setPermission(permission, true);
    }

    @Override
    public boolean removePermission(final String permission) {
        final var granted = group().removePermission(permission);
        final var denied = group().removePermission("-" + permission);
        return granted || denied;
    }

    @Override
    public boolean setPermission(final String permission, final boolean value) {
        final var state = checkPermission(permission).toBoolean();
        if (state != null && state.equals(value)) return false;
        group().removePermission(value ? "-" + permission : permission);
        group().addPermission(!value ? "-" + permission : permission);
        return true;
    }

    @Override
    public <T> Optional<T> getInfoNode(final String key, final Function<@Nullable String, @Nullable T> mapper) {
        return Optional.ofNullable(mapper.apply(group().getVariables().getVarString(key)));
    }

    @Override
    public boolean removeInfoNode(final String key) {
        if (!hasInfoNode(key)) return false;
        group().getVariables().removeVar(key);
        return true;
    }

    @Override
    public boolean setInfoNode(final String key, @Nullable final String value) {
        group().getVariables().addVar(key, value);
        return true;
    }

    @Override
    public boolean hasInfoNode(final String key) {
        return group().getVariables().hasVar(key);
    }
}
