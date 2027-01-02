package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.milkbowl.vault2.chat.ChatUnlocked;
import net.milkbowl.vault2.helper.subject.Subject;
import net.milkbowl.vault2.permission.PermissionUnlocked;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.permission.feature.GroupMember;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * A player on the current API of VaultUnlocked.
 */
@NullMarked
public final class UnlockedUser extends UnlockedHolder implements User, GroupMember {
    private final Server server;
    private final UUID uuid;

    public UnlockedUser(
            final PermissionUnlocked permission, @Nullable final ChatUnlocked chat,
            final Server server, final UUID uuid, @Nullable final World world
    ) {
        super(permission, chat, Subject.player(uuid, name(server, uuid)), world);
        this.server = server;
        this.uuid = uuid;
    }

    private static String name(final Server server, final UUID uuid) {
        final var online = server.getPlayer(uuid);
        if (online != null) return online.getName();
        return Objects.requireNonNullElseGet(server.getOfflinePlayer(uuid).getName(), uuid::toString);
    }

    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == GroupMember.class && !permission.hasGroupSupport()) return Optional.empty();
        return super.getFeature(type);
    }

    @Override
    public UUID getUniqueId() {
        return uuid;
    }

    @Override
    public User in(final World world) {
        return new UnlockedUser(permission, chat, server, uuid, world);
    }

    @Override
    public Optional<TriState> getCachedPermission(final String permission) {
        final var online = server.getPlayer(uuid);
        if (online == null || !this.permission.hasSuperPermsSupport()) return Optional.empty();
        if (world != null && !world.equals(online.getWorld())) return Optional.empty();
        return Optional.of(online.permissionValue(permission));
    }

    @Override
    public Effect<Map<String, Boolean>> getPermissions() {
        return Effect.of(() -> {
            final var online = server.getPlayer(uuid);
            return online == null
                    ? Map.of()
                    : online.getEffectivePermissions().stream().collect(Collectors.toUnmodifiableMap(
                            PermissionAttachmentInfo::getPermission, PermissionAttachmentInfo::getValue,
                            (first, second) -> first
                    ));
        });
    }

    @Override
    public Effect<Set<String>> getGroups() {
        return Effect.fromFuture(() -> permission.getGroupsAsync(context, subject))
                .map(groups -> Set.copyOf(Arrays.asList(groups)));
    }

    @Override
    public Effect<Boolean> inGroup(final String group) {
        return Effect.fromFuture(() -> permission.inGroupAsync(context, subject, group));
    }

    @Override
    public Effect<Boolean> addGroup(final String group) {
        return Effect.fromFuture(() -> permission.addGroupAsync(context, subject, group));
    }

    @Override
    public Effect<Boolean> removeGroup(final String group) {
        return Effect.fromFuture(() -> permission.removeGroupAsync(context, subject, group));
    }

    @Override
    public Effect<Optional<String>> getPrimaryGroup() {
        return Effect.<@Nullable String>fromFuture(() -> permission.primaryGroupAsync(context, subject))
                .map(UnlockedHolder::present);
    }

    @Override
    public Effect<Boolean> setPrimaryGroup(final String group) {
        return Effect.defer(
                () -> Effect.fail(new UnsupportedOperationException("VaultUnlocked cannot change the primary group"))
        );
    }
}
