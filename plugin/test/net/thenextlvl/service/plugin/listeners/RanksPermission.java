package net.thenextlvl.service.plugin.listeners;

import net.milkbowl.vault.permission.Permission;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.User;
import org.bukkit.OfflinePlayer;
import org.jspecify.annotations.Nullable;

import java.time.Duration;

/**
 * The permissions of one player on Vault, without groups.
 */
@SuppressWarnings("deprecation")
final class RanksPermission extends Permission {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private final User user;

    RanksPermission(final PermissionController controller, final OfflinePlayer player) {
        this.user = controller.getUser(player);
    }

    @Override
    public String getName() {
        return "Ranks";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public boolean hasSuperPermsCompat() {
        return false;
    }

    @Override
    public boolean hasGroupSupport() {
        return false;
    }

    @Override
    public boolean playerHas(@Nullable final String world, final String player, final String permission) {
        return user.hasPermission(permission).await(TIMEOUT);
    }

    @Override
    public boolean playerAdd(@Nullable final String world, final String player, final String permission) {
        return user.addPermission(permission).await(TIMEOUT);
    }

    @Override
    public boolean playerRemove(@Nullable final String world, final String player, final String permission) {
        return user.removePermission(permission).await(TIMEOUT);
    }

    @Override
    public boolean groupHas(@Nullable final String world, final String group, final String permission) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean groupAdd(@Nullable final String world, final String group, final String permission) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean groupRemove(@Nullable final String world, final String group, final String permission) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean playerInGroup(@Nullable final String world, final String player, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean playerAddGroup(@Nullable final String world, final String player, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean playerRemoveGroup(@Nullable final String world, final String player, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String[] getPlayerGroups(@Nullable final String world, final String player) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getPrimaryGroup(@Nullable final String world, final String player) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String[] getGroups() {
        throw new UnsupportedOperationException();
    }
}
