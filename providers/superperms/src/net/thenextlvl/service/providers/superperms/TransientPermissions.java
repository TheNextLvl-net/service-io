package net.thenextlvl.service.providers.superperms;

import org.bukkit.permissions.Permissible;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.util.Objects;
import java.util.Optional;

/**
 * Changes the permissions of a permissible through a {@link PermissionAttachment} owned by the plugin. The changes
 * last as long as the permissible: a player loses them on leaving.
 * <p>
 * The attachment is found through the permissible's effective permissions, so nothing is kept between calls. An
 * attachment without permissions is removed.
 */
@NullMarked
final class TransientPermissions {
    private TransientPermissions() {
    }

    /**
     * Sets the permission in the plugin's attachment.
     *
     * @return whether the value of the permission changed
     */
    static boolean set(final Plugin plugin, final Permissible permissible, final String permission, final boolean value) {
        final var attachment = attachment(plugin, permissible).orElseGet(() -> permissible.addAttachment(plugin));
        if (Objects.equals(attachment.getPermissions().get(permission), value)) return false;
        attachment.setPermission(permission, value);
        return true;
    }

    /**
     * Removes the permission from the plugin's attachment.
     *
     * @return whether the attachment had the permission
     */
    static boolean unset(final Plugin plugin, final Permissible permissible, final String permission) {
        final var attachment = attachment(plugin, permissible).orElse(null);
        if (attachment == null || !attachment.getPermissions().containsKey(permission)) return false;
        attachment.unsetPermission(permission);
        if (attachment.getPermissions().isEmpty()) permissible.removeAttachment(attachment);
        return true;
    }

    private static Optional<PermissionAttachment> attachment(final Plugin plugin, final Permissible permissible) {
        return permissible.getEffectivePermissions().stream()
                .map(PermissionAttachmentInfo::getAttachment)
                .filter(Objects::nonNull)
                .filter(attachment -> attachment.getPlugin().equals(plugin))
                .findFirst();
    }
}
