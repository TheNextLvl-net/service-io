package net.thenextlvl.service.protection.feature;

import net.thenextlvl.service.Feature;
import net.thenextlvl.service.protection.Area;
import org.bukkit.Location;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;

/**
 * The areas of a protection plugin. Plugins that lock single blocks do not have them.
 *
 * @since 3.0.0
 */
public interface Areas extends Feature {
    /**
     * Returns the areas at a location. An area for the whole rest of the world is not included.
     *
     * @param location the location
     * @return the areas, the one whose rules apply first at the beginning
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    List<Area> getAreas(Location location);
}
