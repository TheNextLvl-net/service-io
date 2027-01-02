package net.thenextlvl.service.providers.superperms;

import org.bukkit.permissions.Permissible;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

/**
 * Changes the permissions of a permissible through a {@link PermissionAttachment} owned by the plugin. The changes
 * last as long as the permissible: a player loses them on leaving.
 * <p>
 * The attachments are remembered per permissible object, weakly, because permission plugins such as LuckPerms do not
 * report the attachment a permission comes from. A player who rejoins is a new object and gets a new attachment. An
 * attachment without permissions is removed.
 */
@NullMarked
final class TransientPermissions {
    private static final Map<Permissible, Owned> ATTACHMENTS = Collections.synchronizedMap(new WeakHashMap<>());

    private TransientPermissions() {
    }

    /**
     * Sets the permission in the plugin's attachment.
     *
     * @return whether the value of the permission changed
     */
    static boolean set(
            final Plugin plugin, final Permissible permissible, final String permission, final boolean value
    ) {
        synchronized (ATTACHMENTS) {
            var attachment = attachment(permissible);
            if (attachment == null) {
                attachment = permissible.addAttachment(plugin);
                ATTACHMENTS.put(
                        permissible, new Owned(new WeakReference<>(permissible), new WeakReference<>(attachment))
                );
            }
            if (Objects.equals(attachment.getPermissions().get(permission), value)) return false;
            attachment.setPermission(permission, value);
            return true;
        }
    }

    /**
     * Removes the permission from the plugin's attachment.
     *
     * @return whether the attachment had the permission
     */
    static boolean unset(final Permissible permissible, final String permission) {
        synchronized (ATTACHMENTS) {
            final var attachment = attachment(permissible);
            if (attachment == null || !attachment.getPermissions().containsKey(permission)) return false;
            attachment.unsetPermission(permission);
            if (attachment.getPermissions().isEmpty()) {
                permissible.removeAttachment(attachment);
                ATTACHMENTS.remove(permissible);
            }
            return true;
        }
    }

    /**
     * Returns the permissions of the plugin's attachment.
     */
    static @Unmodifiable Map<String, Boolean> get(final Permissible permissible) {
        synchronized (ATTACHMENTS) {
            final var attachment = attachment(permissible);
            return attachment != null ? Map.copyOf(attachment.getPermissions()) : Map.of();
        }
    }

    private static @Nullable PermissionAttachment attachment(final Permissible permissible) {
        final var owned = ATTACHMENTS.get(permissible);
        return owned != null && owned.permissible().get() == permissible ? owned.attachment().get() : null;
    }

    /**
     * The attachment of one permissible object. Both are referenced weakly, so the entry does not keep its key alive;
     * the permissible itself keeps its attachment.
     */
    private record Owned(WeakReference<Permissible> permissible, WeakReference<PermissionAttachment> attachment) {
    }
}
