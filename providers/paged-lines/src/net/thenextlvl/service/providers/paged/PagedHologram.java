package net.thenextlvl.service.providers.paged;

import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Location;
import org.jspecify.annotations.NullMarked;

import java.util.List;

/**
 * What {@link LineCycles} need of a hologram of a plugin without paged lines.
 */
@NullMarked
public interface PagedHologram {
    /**
     * Returns the name of the hologram.
     *
     * @return the name
     */
    String getName();

    /**
     * Returns the location of the hologram.
     *
     * @return the location
     */
    Location getLocation();

    /**
     * Reads the lines the plugin shows right now.
     *
     * @return the lines of each page of the hologram
     */
    List<List<HologramLine>> readLines();

    /**
     * Shows other lines, on the thread that owns the hologram.
     *
     * @param lines the lines of each page of the hologram, none of which are paged
     */
    void writeLines(List<List<HologramLine>> lines);

    /**
     * Shows other lines without saving them, on the thread that owns the hologram. The number of lines stays the same.
     *
     * @param lines the lines of each page of the hologram, none of which are paged
     */
    default void showLines(final List<List<HologramLine>> lines) {
        writeLines(lines);
    }

    /**
     * Checks whether the plugin still has the hologram after a restart.
     *
     * @return whether paged lines have to be saved
     */
    boolean isSaved();
}
