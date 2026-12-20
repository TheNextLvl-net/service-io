package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.permission.PermissionController;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

final class PermissionConverter extends PlayerConverter<PermissionController> {
    public PermissionConverter(final Plugin plugin, final PermissionController source, final PermissionController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert(final OfflinePlayer player) {
        return source.resolvePermissionHolder(player).flatMap(holder -> target.resolvePermissionHolder(player)
                .map(targetHolder -> {
                    holder.getPermissions().forEach((permission, value) -> report.expect(targetHolder.setPermission(permission, value),
                            "Permission " + permission + "=" + value + " of player " + describe(player) + " was not set"));
                    return null;
                }));
    }
}
