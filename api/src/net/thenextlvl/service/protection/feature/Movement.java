package net.thenextlvl.service.protection.feature;

import net.thenextlvl.service.Feature;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

/**
 * Protection plugins that can keep entities out of areas or inside of them.
 *
 * @since 3.0.0
 */
public interface Movement extends Feature {
    /**
     * Checks whether an entity can enter the area at a location.
     *
     * @param entity   the entity that wants to enter, or {@code null} if there is none
     * @param location a location in the area
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canEnter(@Nullable Entity entity, Location location);

    /**
     * Checks whether an entity can leave the area at a location.
     *
     * @param entity   the entity that wants to leave, or {@code null} if there is none
     * @param location a location in the area
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canLeave(@Nullable Entity entity, Location location);
}
