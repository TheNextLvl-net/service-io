package net.thenextlvl.service.plugin.listeners;

import net.milkbowl.vault.permission.Permission;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.User;
import org.bukkit.OfflinePlayer;

import java.time.Duration;

/**
 * The permissions of one player on Vault, without groups.
 */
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
    public boolean playerHas(final String world, final String player, final String permission) {
        return user.hasPermission(permission).await(TIMEOUT);
    }

    @Override
    public boolean playerAdd(final String world, final String player, final String permission) {
        return user.addPermission(permission).await(TIMEOUT);
    }

    @Override
    public boolean playerRemove(final String world, final String player, final String permission) {
        return user.removePermission(permission).await(TIMEOUT);
    }

    @Override
    public boolean groupHas(final String world, final String group, final String permission) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean groupAdd(final String world, final String group, final String permission) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean groupRemove(final String world, final String group, final String permission) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean playerInGroup(final String world, final String player, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean playerAddGroup(final String world, final String player, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean playerRemoveGroup(final String world, final String player, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String[] getPlayerGroups(final String world, final String player) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getPrimaryGroup(final String world, final String player) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String[] getGroups() {
        throw new UnsupportedOperationException();
    }
}
