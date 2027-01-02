package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.milkbowl.vault2.chat.Chat;
import net.milkbowl.vault2.permission.Permission;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.permission.feature.GroupMember;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@NullMarked
public final class VaultUnlockedUser extends LegacyHolder implements User, GroupMember {
    private final Permission permission;
    private final @Nullable Chat chat;
    private final OfflinePlayer player;

    public VaultUnlockedUser(
            final Permission permission, @Nullable final Chat chat,
            final OfflinePlayer player, @Nullable final World world
    ) {
        super(world);
        this.permission = permission;
        this.chat = chat;
        this.player = player;
    }

    private Chat chat() {
        if (chat == null) throw new IllegalStateException("There is no chat provider");
        return chat;
    }

    @Override
    protected boolean hasChat() {
        return chat != null;
    }

    @Override
    protected boolean has(final String permission) {
        return this.permission.playerHas(worldName(), player, permission);
    }

    @Override
    protected boolean add(final String permission) {
        return this.permission.playerAdd(worldName(), player, permission);
    }

    @Override
    protected boolean remove(final String permission) {
        return this.permission.playerRemove(worldName(), player, permission);
    }

    @Override
    protected @Nullable String prefix() {
        return chat().getPlayerPrefix(worldName(), player);
    }

    @Override
    protected void prefix(@Nullable final String prefix) {
        chat().setPlayerPrefix(worldName(), player, prefix);
    }

    @Override
    protected @Nullable String suffix() {
        return chat().getPlayerSuffix(worldName(), player);
    }

    @Override
    protected void suffix(@Nullable final String suffix) {
        chat().setPlayerSuffix(worldName(), player, suffix);
    }

    @Override
    protected @Nullable String info(final String key) {
        return chat().getPlayerInfoString(worldName(), player, key, null);
    }

    @Override
    protected void info(final String key, @Nullable final String value) {
        chat().setPlayerInfoString(worldName(), player, key, value);
    }

    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == GroupMember.class && !permission.hasGroupSupport()) return Optional.empty();
        return super.getFeature(type);
    }

    @Override
    public UUID getUniqueId() {
        return player.getUniqueId();
    }

    @Override
    public User in(final World world) {
        return new VaultUnlockedUser(permission, chat, player, world);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Vault cannot tell a denied permission from one that is not set, but Bukkit can for online players.
     */
    @Override
    public Effect<TriState> checkPermission(final String permission) {
        return Effect.of(() -> getCachedPermission(permission).orElseGet(() -> TriState.byBoolean(has(permission))));
    }

    @Override
    public Optional<TriState> getCachedPermission(final String permission) {
        final var online = player.getPlayer();
        if (online == null || !this.permission.hasSuperPermsCompat()) return Optional.empty();
        if (world != null && !world.equals(online.getWorld())) return Optional.empty();
        return Optional.of(online.permissionValue(permission));
    }

    @Override
    public Effect<Map<String, Boolean>> getPermissions() {
        return Effect.of(() -> {
            final var online = player.getPlayer();
            return online == null
                    ? Map.of()
                    : online.getEffectivePermissions().stream().collect(Collectors.toUnmodifiableMap(
                            PermissionAttachmentInfo::getPermission, PermissionAttachmentInfo::getValue,
                            (first, second) -> first
                    ));
        });
    }

    @Override
    public Optional<String> getCachedPrefix() {
        return chat != null && player.isOnline() ? present(prefix()) : Optional.empty();
    }

    @Override
    public Optional<String> getCachedSuffix() {
        return chat != null && player.isOnline() ? present(suffix()) : Optional.empty();
    }

    @Override
    public Effect<Set<String>> getGroups() {
        return Effect.of(() -> Set.copyOf(Arrays.asList(permission.getPlayerGroups(worldName(), player))));
    }

    @Override
    public Effect<Boolean> inGroup(final String group) {
        return Effect.of(() -> permission.playerInGroup(worldName(), player, group));
    }

    @Override
    public Effect<Boolean> addGroup(final String group) {
        return Effect.of(() -> {
            return permission.playerAddGroup(worldName(), player, group);
        });
    }

    @Override
    public Effect<Boolean> removeGroup(final String group) {
        return Effect.of(() -> {
            return permission.playerRemoveGroup(worldName(), player, group);
        });
    }

    @Override
    public Effect<Optional<String>> getPrimaryGroup() {
        return Effect.of(() -> present(permission.getPrimaryGroup(worldName(), player)));
    }

    @Override
    public Effect<Boolean> setPrimaryGroup(final String group) {
        return Effect.defer(
                () -> Effect.fail(new UnsupportedOperationException("Vault cannot change the primary group"))
        );
    }
}
