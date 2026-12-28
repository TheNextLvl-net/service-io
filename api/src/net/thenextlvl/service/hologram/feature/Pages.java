package net.thenextlvl.service.hologram.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} with several pages, of which each player sees one.
 *
 * @since 3.0.0
 */
public interface Pages extends Feature {
    /**
     * Returns the lines of every page.
     *
     * @return the pages, at least one
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    List<List<HologramLine>> getPages();

    /**
     * Replaces all pages.
     *
     * @param pages the lines of each page; an empty list leaves one page without lines
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setPages(List<? extends List<? extends HologramLine>> pages);

    /**
     * Returns the page a player sees.
     *
     * @param player the player
     * @return the index of the page, 0 if the player has not changed the page
     * @since 3.0.0
     */
    @Contract(pure = true)
    int getPage(Player player);

    /**
     * Shows another page to a player.
     *
     * @param player the player
     * @param page   the index of the page
     * @return a lazy effect that produces whether something changed, which is not the case if the player is too far away
     * to see the hologram; it fails with an {@link IndexOutOfBoundsException} if there is no such page
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setPage(Player player, int page);
}
