package net.thenextlvl.service.plugin.wrapper.vaultunlocked;

import net.milkbowl.vault2.chat.Chat;
import net.milkbowl.vault2.permission.Permission;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.plugin.wrapper.Blocking;
import net.thenextlvl.service.plugin.wrapper.Holders;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.function.Function;

/**
 * The prefixes, suffixes and metadata of a permission provider on VaultUnlocked's chat API. Its setters return nothing, so they
 * do not wait for the change to be saved.
 */
@SuppressWarnings("deprecation")
public final class VaultUnlockedChatServiceWrapper extends Chat implements Wrapper {
    private final PermissionController controller;
    private final Holders holders;

    public VaultUnlockedChatServiceWrapper(
            final Permission permission, final PermissionController controller, final Plugin plugin
    ) {
        super(permission);
        this.controller = controller;
        this.holders = new Holders(controller, plugin.getServer());
    }

    @Override
    public String getName() {
        if (controller instanceof Wrapper) return controller.getName();
        return controller.getName() + " Wrapper";
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String getPlayerPrefix(@Nullable final String world, final String player) {
        return getPlayerPrefix(world, holders.player(player));
    }

    @Override
    public String getPlayerPrefix(@Nullable final String world, @Nullable final OfflinePlayer player) {
        return prefix(user(world, player));
    }

    @Override
    public void setPlayerPrefix(@Nullable final String world, final String player, @Nullable final String prefix) {
        setPlayerPrefix(world, holders.player(player), prefix);
    }

    @Override
    public void setPlayerPrefix(
            @Nullable final String world, @Nullable final OfflinePlayer player, @Nullable final String prefix
    ) {
        prefixes(user(world, player)).ifPresent(user -> user.setPrefix(value(prefix)).fork());
    }

    @Override
    public String getPlayerSuffix(@Nullable final String world, final String player) {
        return getPlayerSuffix(world, holders.player(player));
    }

    @Override
    public String getPlayerSuffix(@Nullable final String world, @Nullable final OfflinePlayer player) {
        return suffix(user(world, player));
    }

    @Override
    public void setPlayerSuffix(@Nullable final String world, final String player, @Nullable final String suffix) {
        setPlayerSuffix(world, holders.player(player), suffix);
    }

    @Override
    public void setPlayerSuffix(
            @Nullable final String world, @Nullable final OfflinePlayer player, @Nullable final String suffix
    ) {
        prefixes(user(world, player)).ifPresent(user -> user.setSuffix(value(suffix)).fork());
    }

    @Override
    public String getGroupPrefix(@Nullable final String world, final String group) {
        return prefix(group(world, group));
    }

    @Override
    public void setGroupPrefix(@Nullable final String world, final String group, @Nullable final String prefix) {
        prefixes(group(world, group)).ifPresent(holder -> holder.setPrefix(value(prefix)).fork());
    }

    @Override
    public String getGroupSuffix(@Nullable final String world, final String group) {
        return suffix(group(world, group));
    }

    @Override
    public void setGroupSuffix(@Nullable final String world, final String group, @Nullable final String suffix) {
        prefixes(group(world, group)).ifPresent(holder -> holder.setSuffix(value(suffix)).fork());
    }

    @Override
    public int getPlayerInfoInteger(
            @Nullable final String world, final String player, final String node, final int defaultValue
    ) {
        return getPlayerInfoInteger(world, holders.player(player), node, defaultValue);
    }

    @Override
    public int getPlayerInfoInteger(
            @Nullable final String world, @Nullable final OfflinePlayer player,
            final String node, final int defaultValue
    ) {
        return number(info(user(world, player), node), Integer::valueOf, defaultValue);
    }

    @Override
    public void setPlayerInfoInteger(
            @Nullable final String world, final String player, final String node, final int value
    ) {
        setPlayerInfoInteger(world, holders.player(player), node, value);
    }

    @Override
    public void setPlayerInfoInteger(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String node, final int value
    ) {
        setPlayerInfoString(world, player, node, String.valueOf(value));
    }

    @Override
    public int getGroupInfoInteger(
            @Nullable final String world, final String group, final String node, final int defaultValue
    ) {
        return number(info(group(world, group), node), Integer::valueOf, defaultValue);
    }

    @Override
    public void setGroupInfoInteger(
            @Nullable final String world, final String group, final String node, final int value
    ) {
        setGroupInfoString(world, group, node, String.valueOf(value));
    }

    @Override
    public double getPlayerInfoDouble(
            @Nullable final String world, final String player, final String node, final double defaultValue
    ) {
        return getPlayerInfoDouble(world, holders.player(player), node, defaultValue);
    }

    @Override
    public double getPlayerInfoDouble(
            @Nullable final String world, @Nullable final OfflinePlayer player,
            final String node, final double defaultValue
    ) {
        return number(info(user(world, player), node), Double::valueOf, defaultValue);
    }

    @Override
    public void setPlayerInfoDouble(
            @Nullable final String world, final String player, final String node, final double value
    ) {
        setPlayerInfoDouble(world, holders.player(player), node, value);
    }

    @Override
    public void setPlayerInfoDouble(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String node, final double value
    ) {
        setPlayerInfoString(world, player, node, String.valueOf(value));
    }

    @Override
    public double getGroupInfoDouble(
            @Nullable final String world, final String group, final String node, final double defaultValue
    ) {
        return number(info(group(world, group), node), Double::valueOf, defaultValue);
    }

    @Override
    public void setGroupInfoDouble(
            @Nullable final String world, final String group, final String node, final double value
    ) {
        setGroupInfoString(world, group, node, String.valueOf(value));
    }

    @Override
    public boolean getPlayerInfoBoolean(
            @Nullable final String world, final String player, final String node, final boolean defaultValue
    ) {
        return getPlayerInfoBoolean(world, holders.player(player), node, defaultValue);
    }

    @Override
    public boolean getPlayerInfoBoolean(
            @Nullable final String world, @Nullable final OfflinePlayer player,
            final String node, final boolean defaultValue
    ) {
        return info(user(world, player), node).map(Boolean::parseBoolean).orElse(defaultValue);
    }

    @Override
    public void setPlayerInfoBoolean(
            @Nullable final String world, final String player, final String node, final boolean value
    ) {
        setPlayerInfoBoolean(world, holders.player(player), node, value);
    }

    @Override
    public void setPlayerInfoBoolean(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String node, final boolean value
    ) {
        setPlayerInfoString(world, player, node, String.valueOf(value));
    }

    @Override
    public boolean getGroupInfoBoolean(
            @Nullable final String world, final String group, final String node, final boolean defaultValue
    ) {
        return info(group(world, group), node).map(Boolean::parseBoolean).orElse(defaultValue);
    }

    @Override
    public void setGroupInfoBoolean(
            @Nullable final String world, final String group, final String node, final boolean value
    ) {
        setGroupInfoString(world, group, node, String.valueOf(value));
    }

    @Override
    public String getPlayerInfoString(
            @Nullable final String world, final String player, final String node, final String defaultValue
    ) {
        return getPlayerInfoString(world, holders.player(player), node, defaultValue);
    }

    @Override
    public String getPlayerInfoString(
            @Nullable final String world, @Nullable final OfflinePlayer player,
            final String node, final String defaultValue
    ) {
        return info(user(world, player), node).orElse(defaultValue);
    }

    @Override
    public void setPlayerInfoString(
            @Nullable final String world, final String player, final String node, @Nullable final String value
    ) {
        setPlayerInfoString(world, holders.player(player), node, value);
    }

    @Override
    public void setPlayerInfoString(
            @Nullable final String world, @Nullable final OfflinePlayer player,
            final String node, @Nullable final String value
    ) {
        metadata(user(world, player)).ifPresent(metadata -> metadata.setMetadata(node, value).fork());
    }

    @Override
    public String getGroupInfoString(
            @Nullable final String world, final String group, final String node, final String defaultValue
    ) {
        return info(group(world, group), node).orElse(defaultValue);
    }

    @Override
    public void setGroupInfoString(
            @Nullable final String world, final String group, final String node, @Nullable final String value
    ) {
        metadata(group(world, group)).ifPresent(metadata -> metadata.setMetadata(node, value).fork());
    }

    private Optional<PermissionHolder> user(@Nullable final String world, @Nullable final OfflinePlayer player) {
        return holders.user(player, world).map(Function.identity());
    }

    private Optional<PermissionHolder> group(@Nullable final String world, final String group) {
        return controller.hasFeature(Groups.class) ? Optional.of(holders.group(group, world)) : Optional.empty();
    }

    private String prefix(final Optional<PermissionHolder> holder) {
        return prefixes(holder)
                .flatMap(found -> found.getCachedPrefix()
                        .or(() -> Blocking.await(found.getPrefix(), Optional.empty(), controller.getName())))
                .orElse("");
    }

    private String suffix(final Optional<PermissionHolder> holder) {
        return prefixes(holder)
                .flatMap(found -> found.getCachedSuffix()
                        .or(() -> Blocking.await(found.getSuffix(), Optional.empty(), controller.getName())))
                .orElse("");
    }

    private Optional<String> info(final Optional<PermissionHolder> holder, final String node) {
        return metadata(holder).flatMap(metadata ->
                Blocking.await(metadata.getMetadata(node), Optional.empty(), controller.getName()));
    }

    private static Optional<Prefixes> prefixes(final Optional<PermissionHolder> holder) {
        return holder.flatMap(found -> found.getFeature(Prefixes.class));
    }

    private static Optional<Metadata> metadata(final Optional<PermissionHolder> holder) {
        return holder.flatMap(found -> found.getFeature(Metadata.class));
    }

    private static @Nullable String value(@Nullable final String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    private static <T> T number(final Optional<String> value, final Function<String, T> parser, final T defaultValue) {
        try {
            return value.map(parser).orElse(defaultValue);
        } catch (final NumberFormatException e) {
            return defaultValue;
        }
    }
}
