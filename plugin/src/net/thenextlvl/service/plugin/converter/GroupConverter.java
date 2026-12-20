package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.service.group.Group;
import net.thenextlvl.service.group.GroupController;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;

final class GroupConverter extends PlayerConverter<GroupController> {
    public GroupConverter(final Plugin plugin, final GroupController source, final GroupController target) {
        super(plugin, source, target);
    }

    @Override
    public CompletableFuture<Void> convert(final OfflinePlayer player) {
        return source.resolveGroupHolder(player).thenCompose(holder -> target.resolveGroupHolder(player)
                .thenAccept(targetHolder -> {
                    final var who = " of player " + describe(player) + " was not set";
                    holder.getGroups().forEach(group -> report.expect(targetHolder.addGroup(group), "Group membership '" + group + "'" + who));
                    holder.getPermissions().forEach((permission, value) -> report.expect(
                            targetHolder.setPermission(permission, value), "Permission " + permission + "=" + value + who));
                    final var primary = holder.getPrimaryGroup();
                    report.expect(targetHolder.setPrimaryGroup(primary), "Primary group '" + primary + "'" + who);
                }));
    }

    @Override
    public CompletableFuture<Void> convert() {
        return source.loadGroups().thenCompose(groups -> CompletableFuture.allOf(groups.stream()
                        .map(group -> isolate("group " + describe(group), () -> convert(group)))
                        .toArray(CompletableFuture[]::new))
        ).thenCompose(ignored -> super.convert());
    }

    private CompletableFuture<Void> convert(final Group group) {
        return group.getWorld()
                .map(world -> target.createGroup(group.getName(), world))
                .orElseGet(() -> target.createGroup(group.getName()))
                .thenAccept(targetGroup -> {
                    final var which = " of group " + describe(group) + " was not set";
                    group.getDisplayName().ifPresent(name -> report.expect(targetGroup.setDisplayName(name), "Display name '" + name + "'" + which));
                    group.getPermissions().forEach((permission, value) -> report.expect(
                            targetGroup.setPermission(permission, value), "Permission " + permission + "=" + value + which));
                    group.getPrefixes().forEach((priority, prefix) -> report.expect(
                            targetGroup.setPrefix(prefix, priority), "Prefix '" + prefix + "' (priority " + priority + ")" + which));
                    group.getSuffixes().forEach((priority, suffix) -> report.expect(
                            targetGroup.setSuffix(suffix, priority), "Suffix '" + suffix + "' (priority " + priority + ")" + which));
                    group.getWeight().ifPresent(weight -> report.expect(targetGroup.setWeight(weight), "Weight " + weight + which));
                });
    }

    private static String describe(final Group group) {
        return "'" + group.getName() + "'" + group.getWorld().map(world -> " in world " + world.getName()).orElse("");
    }
}
