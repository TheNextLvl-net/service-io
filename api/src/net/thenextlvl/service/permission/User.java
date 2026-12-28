package net.thenextlvl.service.permission;

import org.bukkit.World;
import org.jetbrains.annotations.Contract;

import java.util.UUID;

/**
 * A player as the {@link PermissionController permission provider} knows them.
 *
 * @see PermissionHolder
 * @since 3.0.0
 */
public interface User extends PermissionHolder {
    /**
     * Returns the unique id of the player.
     *
     * @return the unique id
     * @since 3.0.0
     */
    @Contract(pure = true)
    UUID getUniqueId();

    @Override
    @Contract(pure = true)
    User in(World world);
}
