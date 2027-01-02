package net.thenextlvl.service.plugin.wrapper.vaultunlocked;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.milkbowl.vault2.permission.Permission;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.plugin.wrapper.Blocking;
import net.thenextlvl.service.plugin.wrapper.Holders;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

@SuppressWarnings("deprecation")
public final class VaultUnlockedPermissionServiceWrapper extends Permission implements Wrapper {
    private final PermissionController controller;
    private final Holders holders;

    public VaultUnlockedPermissionServiceWrapper(final PermissionController controller, final Plugin plugin) {
        this.controller = controller;
        this.holders = new Holders(controller, plugin.getServer());
        super.plugin = plugin;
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
    public boolean hasSuperPermsCompat() {
        return true;
    }

    @Override
    public boolean playerHas(@Nullable final String world, final String player, final String permission) {
        return playerHas(world, holders.player(player), permission);
    }

    @Override
    public boolean playerHas(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String permission
    ) {
        return holders.user(player, world).map(user -> has(user, permission)).orElse(false);
    }

    @Override
    public boolean playerAdd(@Nullable final String world, final String player, final String permission) {
        return playerAdd(world, holders.player(player), permission);
    }

    @Override
    public boolean playerAdd(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String permission
    ) {
        return answer(holders.user(player, world), user -> user.addPermission(permission));
    }

    @Override
    public boolean playerRemove(@Nullable final String world, final String player, final String permission) {
        return playerRemove(world, holders.player(player), permission);
    }

    @Override
    public boolean playerRemove(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String permission
    ) {
        return answer(holders.user(player, world), user -> user.removePermission(permission));
    }

    @Override
    public boolean groupHas(@Nullable final String world, final String group, final String permission) {
        return has(group(world, group), permission);
    }

    @Override
    public boolean groupAdd(@Nullable final String world, final String group, final String permission) {
        return answer(Optional.of(group(world, group)), holder -> holder.addPermission(permission));
    }

    @Override
    public boolean groupRemove(@Nullable final String world, final String group, final String permission) {
        return answer(Optional.of(group(world, group)), holder -> holder.removePermission(permission));
    }

    @Override
    public boolean playerInGroup(@Nullable final String world, final String player, final String group) {
        return playerInGroup(world, holders.player(player), group);
    }

    @Override
    public boolean playerInGroup(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String group
    ) {
        return answer(member(world, player), member -> member.inGroup(group));
    }

    @Override
    public boolean playerAddGroup(@Nullable final String world, final String player, final String group) {
        return playerAddGroup(world, holders.player(player), group);
    }

    @Override
    public boolean playerAddGroup(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String group
    ) {
        return answer(member(world, player), member -> member.addGroup(group));
    }

    @Override
    public boolean playerRemoveGroup(@Nullable final String world, final String player, final String group) {
        return playerRemoveGroup(world, holders.player(player), group);
    }

    @Override
    public boolean playerRemoveGroup(
            @Nullable final String world, @Nullable final OfflinePlayer player, final String group
    ) {
        return answer(member(world, player), member -> member.removeGroup(group));
    }

    @Override
    public String[] getPlayerGroups(@Nullable final String world, final String player) {
        return getPlayerGroups(world, holders.player(player));
    }

    @Override
    public String[] getPlayerGroups(@Nullable final String world, @Nullable final OfflinePlayer player) {
        return member(world, player)
                .map(member -> Blocking.await(member.getGroups(), Set.of(), controller.getName()))
                .orElseGet(Set::of).toArray(String[]::new);
    }

    @Override
    public String getPrimaryGroup(@Nullable final String world, final String player) {
        return getPrimaryGroup(world, holders.player(player));
    }

    @Override
    public String getPrimaryGroup(@Nullable final String world, @Nullable final OfflinePlayer player) {
        return member(world, player)
                .flatMap(member -> Blocking.await(member.getPrimaryGroup(), Optional.empty(), controller.getName()))
                .orElse("");
    }

    @Override
    public String[] getGroups() {
        return Blocking.await(controller.require(Groups.class).getGroups(), Set.of(), controller.getName()).stream()
                .map(Group::getName)
                .distinct()
                .toArray(String[]::new);
    }

    @Override
    public boolean hasGroupSupport() {
        return controller.hasFeature(Groups.class);
    }

    private Optional<GroupMember> member(@Nullable final String world, @Nullable final OfflinePlayer player) {
        return holders.user(player, world).map(user -> user.require(GroupMember.class));
    }

    private Group group(@Nullable final String world, final String group) {
        return holders.group(group, world);
    }

    private boolean has(final PermissionHolder holder, final String permission) {
        return holder.getCachedPermission(permission).orElseGet(
                () -> Blocking.await(holder.checkPermission(permission), TriState.NOT_SET, controller.getName())
        ) == TriState.TRUE;
    }

    private <H> boolean answer(final Optional<H> holder, final Function<H, Effect<Boolean>> question) {
        return holder.map(found -> Blocking.await(question.apply(found), false, controller.getName())).orElse(false);
    }
}
