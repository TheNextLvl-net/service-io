package net.thenextlvl.service.providers.groupmanager;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.providers.temporary.TemporaryData;
import org.anjocaido.groupmanager.data.DataUnit;
import org.anjocaido.groupmanager.data.Variables;
import org.anjocaido.groupmanager.utils.PermissionCheckResult;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A user or group of GroupManager, in the data of one world. GroupManager keeps everything in memory, where its
 * commands change it on the server thread, and saves it from time to time. A permission is denied with a minus in front
 * of it, and granted despite a denied wildcard with a plus.
 *
 * @param <D> the type of the holder in GroupManager
 */
@NullMarked
abstract class GroupManagerHolder<D extends DataUnit> implements PermissionHolder, Prefixes, Metadata {
    private static final String DENIED = "-";
    private static final String EXCEPTION = "+";
    private static final String PREFIX = "prefix";
    private static final String SUFFIX = "suffix";

    protected final GroupManagerPermissionController controller;
    protected final @Nullable World world;
    protected final boolean permanent;

    /**
     * Creates the holder.
     *
     * @param controller the controller
     * @param world      the world, or {@code null} for the default one
     * @param permanent  whether to leave out what expires, see {@link TemporaryData#permanent()}
     */
    protected GroupManagerHolder(
            final GroupManagerPermissionController controller, @Nullable final World world, final boolean permanent
    ) {
        this.controller = controller;
        this.world = world;
        this.permanent = permanent;
    }

    protected abstract Optional<D> find();

    protected abstract Variables variables(D data);

    protected abstract PermissionCheckResult check(D data, String permission);

    /**
     * Returns a variable that applies to the holder, including an inherited one.
     */
    protected abstract @Nullable String inherited(D data, String variable);

    /**
     * Gives online players the permissions they have now.
     */
    protected abstract void refresh();

    @CheckReturnValue
    @Contract(pure = true)
    protected final <T> Effect<T> read(final Function<? super D, ? extends T> reader, final T missing) {
        return Effect.of(() -> find().<T>map(reader).orElse(missing));
    }

    @CheckReturnValue
    @Contract(pure = true)
    protected final Effect<Boolean> change(final Predicate<? super D> change) {
        return controller.change(() -> find().filter(change).isPresent());
    }

    @CheckReturnValue
    @Contract(pure = true)
    protected final Effect<Boolean> changePermissions(final Predicate<? super D> change) {
        return change(change.and(data -> {
            refresh();
            return true;
        }));
    }

    private static boolean expires(final DataUnit data, final String permission) {
        return data.getPermissions().getOrDefault(permission, 0L) != 0;
    }

    protected static Stream<String> temporaryPermissions(final DataUnit data) {
        return data.getPermissionList().stream()
                .filter(permission -> expires(data, permission))
                .map(permission -> "Permission " + permission);
    }

    private TriState state(final D data, final String permission) {
        return switch (check(data, permission).resultType) {
            case FOUND -> TriState.TRUE;
            case NEGATION, EXCEPTION -> TriState.FALSE;
            default -> TriState.NOT_SET;
        };
    }

    @Override
    public Optional<World> getWorld() {
        return Optional.ofNullable(world);
    }

    @Override
    public Effect<TriState> checkPermission(final String permission) {
        return read(data -> state(data, permission), TriState.NOT_SET);
    }

    @Override
    public Optional<TriState> getCachedPermission(final String permission) {
        return find().map(data -> state(data, permission));
    }

    @Override
    public Effect<Map<String, Boolean>> getPermissions() {
        return read(data -> data.getPermissionList().stream().distinct()
                .filter(permission -> !permanent || !expires(data, permission))
                .collect(Collectors.toUnmodifiableMap(
                        permission -> permission.startsWith(DENIED) || permission.startsWith(EXCEPTION)
                                ? permission.substring(1)
                                : permission,
                        permission -> !permission.startsWith(DENIED), (first, second) -> first && second
                )), Map.of());
    }

    @Override
    public Effect<Boolean> setPermission(final String permission, final boolean value) {
        return changePermissions(data -> {
            final var added = value ? permission : DENIED + permission;
            if (data.hasSamePermissionNode(added)) return false;
            data.removePermission(value ? DENIED + permission : permission);
            data.addPermission(added);
            return true;
        });
    }

    @Override
    public Effect<Boolean> removePermission(final String permission) {
        return changePermissions(data -> data.removePermission(permission)
                | data.removePermission(DENIED + permission) | data.removePermission(EXCEPTION + permission));
    }

    @Override
    public Effect<Optional<String>> getPrefix() {
        return Effect.of(this::getCachedPrefix);
    }

    @Override
    public Optional<String> getCachedPrefix() {
        return find().map(data -> inherited(data, PREFIX)).filter(prefix -> !prefix.isEmpty());
    }

    @Override
    public Effect<Boolean> setPrefix(@Nullable final String prefix) {
        return setMetadata(PREFIX, prefix);
    }

    @Override
    public Effect<Optional<String>> getSuffix() {
        return Effect.of(this::getCachedSuffix);
    }

    @Override
    public Optional<String> getCachedSuffix() {
        return find().map(data -> inherited(data, SUFFIX)).filter(suffix -> !suffix.isEmpty());
    }

    @Override
    public Effect<Boolean> setSuffix(@Nullable final String suffix) {
        return setMetadata(SUFFIX, suffix);
    }

    @Override
    public Effect<Optional<String>> getMetadata(final String key) {
        return read(
                data -> Optional.ofNullable(inherited(data, key)).filter(value -> !value.isEmpty()), Optional.empty()
        );
    }

    @Override
    public Effect<Boolean> setMetadata(final String key, @Nullable final String value) {
        return change(data -> {
            final var variables = variables(data);
            final var before = variables.hasVar(key) ? variables.getVarString(key) : null;
            if (value == null ? before == null : value.equals(before)) return false;
            if (value == null) variables.removeVar(key);
            else variables.addVar(key, value);
            return true;
        });
    }
}
