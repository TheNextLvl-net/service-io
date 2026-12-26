package net.thenextlvl.service.plugin.listeners;

import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;

import java.util.HashMap;
import java.util.Map;

/**
 * The prefixes of players on Vault, which are empty if there is none.
 */
final class PrefixesChat extends Chat {
    private final Map<String, String> prefixes = new HashMap<>();

    PrefixesChat(final Permission permission) {
        super(permission);
    }

    @Override
    public String getName() {
        return "Prefixes";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String getPlayerPrefix(final String world, final String player) {
        return prefixes.getOrDefault(player, "");
    }

    @Override
    public void setPlayerPrefix(final String world, final String player, final String prefix) {
        prefixes.put(player, prefix);
    }

    @Override
    public String getPlayerSuffix(final String world, final String player) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerSuffix(final String world, final String player, final String value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getPlayerInfoInteger(final String world, final String player, final String node, final int defaultValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerInfoInteger(final String world, final String player, final String node, final int value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public double getPlayerInfoDouble(final String world, final String player, final String node, final double defaultValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerInfoDouble(final String world, final String player, final String node, final double value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean getPlayerInfoBoolean(final String world, final String player, final String node, final boolean defaultValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerInfoBoolean(final String world, final String player, final String node, final boolean value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getPlayerInfoString(final String world, final String player, final String node, final String defaultValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerInfoString(final String world, final String player, final String node, final String value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getGroupPrefix(final String world, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupPrefix(final String world, final String group, final String value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getGroupSuffix(final String world, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupSuffix(final String world, final String group, final String value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getGroupInfoInteger(final String world, final String group, final String node, final int defaultValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupInfoInteger(final String world, final String group, final String node, final int value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public double getGroupInfoDouble(final String world, final String group, final String node, final double defaultValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupInfoDouble(final String world, final String group, final String node, final double value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean getGroupInfoBoolean(final String world, final String group, final String node, final boolean defaultValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupInfoBoolean(final String world, final String group, final String node, final boolean value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getGroupInfoString(final String world, final String group, final String node, final String defaultValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupInfoString(final String world, final String group, final String node, final String value) {
        throw new UnsupportedOperationException();
    }
}
