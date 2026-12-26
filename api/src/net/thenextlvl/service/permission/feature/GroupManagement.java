package net.thenextlvl.service.permission.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.permission.Group;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * Supported by {@link net.thenextlvl.service.permission.PermissionController permission providers} in which groups can
 * be created and deleted.
 *
 * @since 3.0.0
 */
public interface GroupManagement extends Feature {
    /**
     * Creates a group. If the provider has separate groups for each world, the group is created in the world it is
     * {@linkplain Group#in(org.bukkit.World) limited to}, or else in the default world.
     *
     * @param group the group, as returned by
     *              {@link net.thenextlvl.service.permission.PermissionController#getGroup(String)}
     * @return a lazy effect that produces {@code true} if the group was created, {@code false} if it already existed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> createGroup(Group group);

    /**
     * Deletes a group.
     *
     * @param group the group
     * @return a lazy effect that produces {@code true} if the group was deleted, {@code false} if it did not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteGroup(Group group);
}
