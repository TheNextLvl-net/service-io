package net.thenextlvl.service.plugin.wrapper.vaultunlocked;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.milkbowl.vault2.helper.context.Context;
import net.milkbowl.vault2.helper.subject.Subject;
import net.milkbowl.vault2.permission.PermissionUnlocked;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.permission.feature.Inheritance;
import net.thenextlvl.service.plugin.wrapper.Blocking;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.providers.superperms.SuperPermsPermissionController;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Permissions on the current API of VaultUnlocked, which can tell a denied permission from one that is not set.
 * <p>
 * The groups of a group are its parents. Transient permissions are set on the player in Bukkit and end when the player
 * leaves, so only online players can have them.
 */
@NullMarked
public final class PermissionUnlockedServiceWrapper implements PermissionUnlocked, Wrapper {
    private final PermissionController controller;
    private final PermissionController transientPermissions;
    private final Subjects subjects;

    public PermissionUnlockedServiceWrapper(final PermissionController controller, final Plugin plugin) {
        this.controller = controller;
        this.transientPermissions = new SuperPermsPermissionController(plugin);
        this.subjects = new Subjects(controller, plugin.getServer());
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String getName() {
        return controller.getName();
    }

    @Override
    public boolean hasGroupSupport() {
        return controller.hasFeature(Groups.class);
    }

    @Override
    public boolean hasSuperPermsSupport() {
        return true;
    }

    @Override
    public net.milkbowl.vault2.helper.TriState has(
            final Context context, final Subject subject, final String permission
    ) {
        final var user = subjects.user(context, subject);
        final var cached = user.flatMap(found -> found.getCachedPermission(permission));
        return state(cached.orElseGet(() -> await(
                user.map(found -> found.checkPermission(permission))
                        .orElseGet(() -> check(subjects.find(context, subject), permission)),
                TriState.NOT_SET
        )));
    }

    @Override
    public CompletableFuture<net.milkbowl.vault2.helper.TriState> hasAsync(
            final Context context, final Subject subject, final String permission
    ) {
        final var cached = subjects.user(context, subject).flatMap(found -> found.getCachedPermission(permission));
        if (cached.isPresent()) return CompletableFuture.completedFuture(state(cached.get()));
        return check(subjects.find(context, subject), permission)
                .map(PermissionUnlockedServiceWrapper::state)
                .toFuture();
    }

    @Override
    public net.milkbowl.vault2.helper.TriState groupHas(
            final Context context, final String group, final String permission
    ) {
        return state(await(check(subjects.group(context, group), permission), TriState.NOT_SET));
    }

    @Override
    public CompletableFuture<net.milkbowl.vault2.helper.TriState> groupHasAsync(
            final Context context, final String group, final String permission
    ) {
        return check(subjects.group(context, group), permission)
                .map(PermissionUnlockedServiceWrapper::state)
                .toFuture();
    }

    @Override
    public boolean setPermission(
            final Context context, final Subject subject, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return await(set(subjects.find(context, subject), permission, value), false);
    }

    @Override
    public CompletableFuture<Boolean> setPermissionAsync(
            final Context context, final Subject subject, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return set(subjects.find(context, subject), permission, value).toFuture();
    }

    @Override
    public boolean groupSetPermission(
            final Context context, final String group, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return await(set(subjects.group(context, group), permission, value), false);
    }

    @Override
    public CompletableFuture<Boolean> groupSetPermissionAsync(
            final Context context, final String group, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return set(subjects.group(context, group), permission, value).toFuture();
    }

    @Override
    public boolean setTransientPermission(
            final Context context, final Subject subject, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return await(setTransient(subject, permission, value), false);
    }

    @Override
    public CompletableFuture<Boolean> setTransientPermissionAsync(
            final Context context, final Subject subject, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return setTransient(subject, permission, value).toFuture();
    }

    @Override
    public boolean groupSetTransientPermission(
            final Context context, final String group, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return false;
    }

    @Override
    public CompletableFuture<Boolean> groupSetTransientPermissionAsync(
            final Context context, final String group, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return CompletableFuture.completedFuture(false);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Permission plugins do not tell which permissions are transient, so those are never copied.
     */
    @Override
    public boolean copyPermissions(
            final Context context, final Subject from, final Subject to, final boolean includeTransient
    ) {
        return await(copyPermissions(context, from, to), false);
    }

    @Override
    public CompletableFuture<Boolean> copyPermissionsAsync(
            final Context context, final Subject from, final Subject to, final boolean includeTransient
    ) {
        return copyPermissions(context, from, to).toFuture();
    }

    @Override
    public String[] groups() {
        return controller.getFeature(Groups.class)
                .map(groups -> await(
                        groups.getGroups().map(found -> found.stream()
                                .map(Group::getName).toArray(String[]::new)),
                        new String[0]
                ))
                .orElseGet(() -> new String[0]);
    }

    @Override
    public @Nullable String primaryGroup(final Context context, final Subject subject) {
        return await(primary(context, subject), Optional.empty()).orElse(null);
    }

    @Override
    public CompletableFuture<@Nullable String> primaryGroupAsync(final Context context, final Subject subject) {
        return primary(context, subject).<@Nullable String>map(group -> group.orElse(null)).toFuture();
    }

    @Override
    public String[] getGroups(final Context context, final Subject subject) {
        return await(names(context, subject), Set.of()).toArray(String[]::new);
    }

    @Override
    public CompletableFuture<String[]> getGroupsAsync(final Context context, final Subject subject) {
        return names(context, subject).map(groups -> groups.toArray(String[]::new)).toFuture();
    }

    @Override
    public boolean copyGroups(final Context context, final Subject from, final Subject to) {
        return await(copy(context, from, to), false);
    }

    @Override
    public CompletableFuture<Boolean> copyGroupsAsync(final Context context, final Subject from, final Subject to) {
        return copy(context, from, to).toFuture();
    }

    @Override
    public boolean inGroup(final Context context, final Subject subject) {
        return !await(names(context, subject), Set.of()).isEmpty();
    }

    @Override
    public CompletableFuture<Boolean> inGroupAsync(final Context context, final Subject subject) {
        return names(context, subject).map(groups -> !groups.isEmpty()).toFuture();
    }

    @Override
    public boolean inGroup(final Context context, final Subject subject, final String group) {
        return await(member(context, subject, group), false);
    }

    @Override
    public CompletableFuture<Boolean> inGroupAsync(final Context context, final Subject subject, final String group) {
        return member(context, subject, group).toFuture();
    }

    @Override
    public boolean addGroup(final Context context, final Subject subject, final String group) {
        return await(add(context, subject, group), false);
    }

    @Override
    public CompletableFuture<Boolean> addGroupAsync(final Context context, final Subject subject, final String group) {
        return add(context, subject, group).toFuture();
    }

    @Override
    public boolean removeGroup(final Context context, final Subject subject, final String group) {
        return await(remove(context, subject, group), false);
    }

    @Override
    public CompletableFuture<Boolean> removeGroupAsync(
            final Context context, final Subject subject, final String group
    ) {
        return remove(context, subject, group).toFuture();
    }

    @CheckReturnValue
    @Contract(pure = true)
    private static Effect<TriState> check(final Effect<Optional<PermissionHolder>> holder, final String permission) {
        return holder.flatMap(found -> found.map(present -> present.checkPermission(permission))
                .orElseGet(() -> Effect.succeed(TriState.NOT_SET)));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private static Effect<Boolean> set(
            final Effect<Optional<PermissionHolder>> holder, final String permission,
            final net.milkbowl.vault2.helper.TriState value
    ) {
        return holder.flatMap(
                found -> found.map(present -> set(present, permission, value)).orElseGet(() -> Effect.succeed(false))
        );
    }

    @CheckReturnValue
    @Contract(pure = true)
    private static Effect<Boolean> set(
            final PermissionHolder holder, final String permission, final net.milkbowl.vault2.helper.TriState value
    ) {
        return switch (value) {
            case TRUE -> holder.setPermission(permission, true);
            case FALSE -> holder.setPermission(permission, false);
            case UNDEFINED -> holder.removePermission(permission);
        };
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> setTransient(
            final Subject subject, final String permission, final net.milkbowl.vault2.helper.TriState value
    ) {
        return Effect.defer(() -> Optional.of(subject).filter(Subject::isPlayer).flatMap(Subject::uuid)
                .map(player -> set(transientPermissions.getUser(player), permission, value))
                .orElseGet(() -> Effect.succeed(false)));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> copyPermissions(final Context context, final Subject from, final Subject to) {
        return subjects.find(context, from).zip(subjects.find(context, to), (source, target) -> {
            if (source.isEmpty() || target.isEmpty()) return Effect.succeed(false);
            return source.get()
                    .getPermissions()
                    .flatMap(permissions -> Effect.all(permissions.entrySet().stream()
                            .map(entry -> target.get().setPermission(entry.getKey(), entry.getValue()))
                            .toList()))
                    .map(ignored -> true);
        }).flatMap(Function.identity());
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> copy(final Context context, final Subject from, final Subject to) {
        return names(context, from).flatMap(groups -> Effect.all(groups.stream()
                        .map(group -> add(context, to, group))
                        .toList())
                .map(ignored -> !groups.isEmpty()));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Optional<String>> primary(final Context context, final Subject subject) {
        return Effect.defer(() -> subjects.user(context, subject)
                .flatMap(user -> user.getFeature(GroupMember.class))
                .map(GroupMember::getPrimaryGroup)
                .orElseGet(() -> Effect.succeed(Optional.empty())));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Set<String>> names(final Context context, final Subject subject) {
        return groups(context, subject, GroupMember::getGroups, Inheritance::getParents, Set.of());
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> member(final Context context, final Subject subject, final String group) {
        return groups(context, subject, member -> member.inGroup(group),
                parents -> parents.getParents().map(names -> names.stream().anyMatch(group::equalsIgnoreCase)), false);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> add(final Context context, final Subject subject, final String group) {
        return groups(context, subject, member -> member.addGroup(group), parents -> parents.addParent(group), false);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> remove(final Context context, final Subject subject, final String group) {
        return groups(
                context, subject, member -> member.removeGroup(group), parents -> parents.removeParent(group), false
        );
    }

    @CheckReturnValue
    @Contract(pure = true)
    private <T> Effect<T> groups(
            final Context context, final Subject subject, final Function<GroupMember, Effect<T>> user,
            final Function<Inheritance, Effect<T>> group, final T missing
    ) {
        return subjects.find(context, subject).flatMap(found -> found
                .flatMap(holder -> holder.getFeature(GroupMember.class).map(user)
                        .or(() -> holder.getFeature(Inheritance.class).map(group)))
                .orElseGet(() -> Effect.succeed(missing)));
    }

    private static net.milkbowl.vault2.helper.TriState state(final TriState state) {
        return switch (state) {
            case TRUE -> net.milkbowl.vault2.helper.TriState.TRUE;
            case FALSE -> net.milkbowl.vault2.helper.TriState.FALSE;
            case NOT_SET -> net.milkbowl.vault2.helper.TriState.UNDEFINED;
        };
    }

    private <T> T await(final Effect<T> effect, final T fallback) {
        return Blocking.await(effect, fallback, controller.getName());
    }
}
