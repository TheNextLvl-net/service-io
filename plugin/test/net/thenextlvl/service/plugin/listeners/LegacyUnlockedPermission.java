package net.thenextlvl.service.plugin.listeners;

import net.milkbowl.vault2.permission.Permission;
import org.jspecify.annotations.NullMarked;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Permissions on the old interface of VaultUnlocked, which are the same for everyone.
 */
@NullMarked
@SuppressWarnings("deprecation")
final class LegacyUnlockedPermission extends Permission {
    final Set<String> nodes = ConcurrentHashMap.newKeySet();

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
    public boolean playerHas(final String world, final String player, final String permission) {
        return nodes.contains(permission);
    }

    @Override
    public boolean playerAdd(final String world, final String player, final String permission) {
        return nodes.add(permission);
    }

    @Override
    public boolean playerRemove(final String world, final String player, final String permission) {
        return nodes.remove(permission);
    }

    @Override
    public boolean groupHas(final String world, final String player, final String permission) {
        return false;
    }

    @Override
    public boolean groupAdd(final String world, final String player, final String permission) {
        return false;
    }

    @Override
    public boolean groupRemove(final String world, final String player, final String permission) {
        return false;
    }

    @Override
    public boolean playerInGroup(final String world, final String player, final String permission) {
        return false;
    }

    @Override
    public boolean playerAddGroup(final String world, final String player, final String permission) {
        return false;
    }

    @Override
    public boolean playerRemoveGroup(final String world, final String player, final String permission) {
        return false;
    }

    @Override
    public String[] getPlayerGroups(final String world, final String player) {
        return new String[0];
    }

    @Override
    public String getPrimaryGroup(final String world, final String player) {
        return "";
    }

    @Override
    public String[] getGroups() {
        return new String[0];
    }

    @Override
    public boolean hasGroupSupport() {
        return false;
    }
}
