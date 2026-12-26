package net.thenextlvl.service.permission;

import net.thenextlvl.effect.Effect;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * A group of users, which inherit its permissions, prefix and suffix. A group that does not exist has none of them and
 * cannot be changed.
 *
 * @see PermissionHolder
 * @since 2.2.0
 */
public interface Group extends PermissionHolder {
    /**
     * Returns the name of the group, which identifies it.
     *
     * @return the name
     * @since 2.2.0
     */
    @Contract(pure = true)
    String getName();

    @Override
    @Contract(pure = true)
    Group in(World world);

    /**
     * Returns whether this group exists.
     *
     * @return a lazy effect that produces {@code true} if the group exists
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> exists();
}
