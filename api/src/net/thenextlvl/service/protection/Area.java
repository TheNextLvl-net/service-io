package net.thenextlvl.service.protection;

import net.thenextlvl.service.NativeAccess;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Set;
import java.util.UUID;

/**
 * A protected area, such as a region, a claim or a town.
 * <p>
 * Use {@link #unwrap(Class)} to change it with the plugin's own API.
 *
 * @since 3.0.0
 */
public interface Area extends NativeAccess {
    /**
     * Returns the ID of the area.
     *
     * @return the ID, unique among the areas of the same plugin in the same world
     * @since 3.0.0
     */
    @Contract(pure = true)
    String getId();

    /**
     * Returns the players who own the area.
     *
     * @return the owners, empty if the area belongs to the server
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    Set<UUID> getOwners();

    /**
     * Returns the players who were added to the area, with any rights. Members of a permission group that was added are
     * not included.
     *
     * @return the members without the owners
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    Set<UUID> getMembers();
}
