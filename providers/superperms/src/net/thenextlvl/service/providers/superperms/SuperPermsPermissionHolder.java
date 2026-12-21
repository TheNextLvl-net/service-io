package net.thenextlvl.service.providers.superperms;

import net.kyori.adventure.util.TriState;
import net.thenextlvl.service.permission.PermissionHolder;
import org.bukkit.command.CommandSender;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * The permissions of a command sender as Bukkit resolves them. Changes are made through a permission attachment of the
 * plugin and last until the player leaves.
 *
 * @param plugin the plugin that owns the attachment
 * @param sender the command sender
 */
@NullMarked
public record SuperPermsPermissionHolder(Plugin plugin, CommandSender sender) implements PermissionHolder {
    @Override
    public @Unmodifiable Map<String, Boolean> getPermissions() {
        return sender.getEffectivePermissions().stream()
                .collect(Collectors.toUnmodifiableMap(
                        PermissionAttachmentInfo::getPermission,
                        PermissionAttachmentInfo::getValue
                ));
    }

    @Override
    public TriState checkPermission(final String permission) {
        return sender.permissionValue(permission);
    }

    @Override
    public boolean addPermission(final String permission) {
        return setPermission(permission, true);
    }

    @Override
    public boolean removePermission(final String permission) {
        return TransientPermissions.unset(plugin, sender, permission);
    }

    @Override
    public boolean setPermission(final String permission, final boolean value) {
        return TransientPermissions.set(plugin, sender, permission, value);
    }
}
