package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.group.Group;
import net.thenextlvl.service.group.GroupController;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

final class GroupConverter extends PlayerConverter<GroupController> {
    public GroupConverter(final Plugin plugin, final GroupController source, final GroupController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert(final OfflinePlayer player) {
        return source.resolveGroupHolder(player).flatMap(holder -> target.resolveGroupHolder(player)
                .map(targetHolder -> {
                    final var who = " of player " + describe(player) + " was not set";
                    holder.getGroups().forEach(group -> report.expect(targetHolder.addGroup(group), "Group membership '" + group + "'" + who));
                    holder.getPermissions().forEach((permission, value) -> report.expect(
                            targetHolder.setPermission(permission, value), "Permission " + permission + "=" + value + who));
                    final var primary = holder.getPrimaryGroup();
                    report.expect(targetHolder.setPrimaryGroup(primary), "Primary group '" + primary + "'" + who);
                    return null;
                }));
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return source.loadGroups()
                .flatMap(groups -> isolateAll(groups, group -> "group " + describe(group), this::convert))
                .flatMap(ignored -> super.convert());
    }

    private Effect<@Nullable Void> convert(final Group group) {
        return group.getWorld()
                .map(world -> target.createGroup(group.getName(), world))
                .orElseGet(() -> target.createGroup(group.getName()))
                .map(targetGroup -> {
                    final var which = " of group " + describe(group) + " was not set";
                    group.getDisplayName().ifPresent(name -> report.expect(targetGroup.setDisplayName(name), "Display name '" + name + "'" + which));
                    group.getPermissions().forEach((permission, value) -> report.expect(
                            targetGroup.setPermission(permission, value), "Permission " + permission + "=" + value + which));
                    group.getPrefixes().forEach((priority, prefix) -> report.expect(
                            targetGroup.setPrefix(prefix, priority), "Prefix '" + prefix + "' (priority " + priority + ")" + which));
                    group.getSuffixes().forEach((priority, suffix) -> report.expect(
                            targetGroup.setSuffix(suffix, priority), "Suffix '" + suffix + "' (priority " + priority + ")" + which));
                    group.getWeight().ifPresent(weight -> report.expect(targetGroup.setWeight(weight), "Weight " + weight + which));
                    return null;
                });
    }

    private static String describe(final Group group) {
        return "'" + group.getName() + "'" + group.getWorld().map(world -> " in world " + world.getName()).orElse("");
    }
}
