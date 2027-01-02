package net.thenextlvl.service.plugin.listeners;

import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The prefixes of players on Vault, which are empty if there is none.
 */
@SuppressWarnings("deprecation")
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
    public String getPlayerPrefix(@Nullable final String world, final String player) {
        return prefixes.getOrDefault(player, "");
    }

    @Override
    public void setPlayerPrefix(@Nullable final String world, final String player, final String prefix) {
        prefixes.put(player, prefix);
    }

    @Override
    public String getPlayerSuffix(@Nullable final String world, final String player) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerSuffix(@Nullable final String world, final String player, final String value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getPlayerInfoInteger(
            @Nullable final String world, final String player, final String node, final int defaultValue
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerInfoInteger(
            @Nullable final String world, final String player, final String node, final int value
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public double getPlayerInfoDouble(
            @Nullable final String world, final String player, final String node, final double defaultValue
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerInfoDouble(
            @Nullable final String world, final String player, final String node, final double value
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean getPlayerInfoBoolean(
            @Nullable final String world, final String player, final String node, final boolean defaultValue
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerInfoBoolean(
            @Nullable final String world, final String player, final String node, final boolean value
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getPlayerInfoString(
            @Nullable final String world, final String player, final String node, final String defaultValue
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setPlayerInfoString(
            @Nullable final String world, final String player, final String node, final String value
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getGroupPrefix(@Nullable final String world, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupPrefix(@Nullable final String world, final String group, final String value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getGroupSuffix(@Nullable final String world, final String group) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupSuffix(@Nullable final String world, final String group, final String value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int getGroupInfoInteger(
            @Nullable final String world, final String group, final String node, final int defaultValue
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupInfoInteger(
            @Nullable final String world, final String group, final String node, final int value
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public double getGroupInfoDouble(
            @Nullable final String world, final String group, final String node, final double defaultValue
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupInfoDouble(
            @Nullable final String world, final String group, final String node, final double value
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean getGroupInfoBoolean(
            @Nullable final String world, final String group, final String node, final boolean defaultValue
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupInfoBoolean(
            @Nullable final String world, final String group, final String node, final boolean value
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public String getGroupInfoString(
            @Nullable final String world, final String group, final String node, final String defaultValue
    ) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void setGroupInfoString(
            @Nullable final String world, final String group, final String node, final String value
    ) {
        throw new UnsupportedOperationException();
    }
}
