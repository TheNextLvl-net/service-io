package net.thenextlvl.service.permission.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.permission.Group;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Set;

/**
 * Supported by {@link net.thenextlvl.service.permission.PermissionController permission providers} that have groups. Their
 * users are {@link GroupMember group members}.
 *
 * @since 3.0.0
 */
public interface Groups extends Feature {
    /**
     * Returns a group. This does not load or create anything and works for every name; whether the group exists is told
     * by {@link Group#exists()}.
     *
     * @param name the name of the group
     * @return the group
     * @since 3.0.0
     */
    @Contract(pure = true)
    Group getGroup(String name);

    /**
     * Returns every group. Providers with separate groups for each world return the groups of all worlds.
     *
     * @return a lazy effect that produces the groups
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<Group>> getGroups();
}
