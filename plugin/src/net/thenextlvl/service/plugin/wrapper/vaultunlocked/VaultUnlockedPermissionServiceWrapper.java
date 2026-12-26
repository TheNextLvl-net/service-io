package net.thenextlvl.service.plugin.wrapper.vaultunlocked;

import net.kyori.adventure.util.TriState;
import net.milkbowl.vault2.permission.Permission;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.plugin.wrapper.Blocking;
import net.thenextlvl.service.plugin.wrapper.Holders;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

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
        return holders.user(player, world).map(user -> has(user, permission)).orElse(false);
    }

    @Override
    public boolean playerAdd(@Nullable final String world, final String player, final String permission) {
        return answer(holders.user(player, world), user -> user.addPermission(permission));
    }

    @Override
    public boolean playerRemove(@Nullable final String world, final String player, final String permission) {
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
        return answer(user(world, player), user -> user.inGroup(group));
    }

    @Override
    public boolean playerAddGroup(@Nullable final String world, final String player, final String group) {
        return answer(user(world, player), user -> user.addGroup(group));
    }

    @Override
    public boolean playerRemoveGroup(@Nullable final String world, final String player, final String group) {
        return answer(user(world, player), user -> user.removeGroup(group));
    }

    @Override
    public String[] getPlayerGroups(@Nullable final String world, final String player) {
        return user(world, player)
                .map(user -> Blocking.await(user.getGroups(), Set.<String>of(), controller.getName()))
                .orElseGet(Set::of).toArray(String[]::new);
    }

    @Override
    public String getPrimaryGroup(@Nullable final String world, final String player) {
        return user(world, player)
                .flatMap(user -> Blocking.await(user.getPrimaryGroup(), Optional.<String>empty(), controller.getName()))
                .orElse("");
    }

    @Override
    public String[] getGroups() {
        requireGroups();
        return Blocking.await(controller.getGroups(), Set.<Group>of(), controller.getName()).stream()
                .map(Group::getName)
                .distinct()
                .toArray(String[]::new);
    }

    @Override
    public boolean hasGroupSupport() {
        return controller.supportsGroups();
    }

    private Optional<User> user(@Nullable final String world, final String player) {
        requireGroups();
        return holders.user(player, world);
    }

    private Group group(@Nullable final String world, final String group) {
        requireGroups();
        return holders.group(group, world);
    }

    private boolean has(final PermissionHolder holder, final String permission) {
        return holder.getCachedPermission(permission)
                .orElseGet(() -> Blocking.await(holder.checkPermission(permission), TriState.NOT_SET, controller.getName()))
                == TriState.TRUE;
    }

    private <H extends PermissionHolder> boolean answer(final Optional<H> holder, final Function<H, Effect<Boolean>> question) {
        return holder.map(found -> Blocking.await(question.apply(found), false, controller.getName())).orElse(false);
    }

    private void requireGroups() {
        if (!hasGroupSupport()) throw new UnsupportedOperationException(getName() + " has no group support");
    }
}
