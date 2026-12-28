package net.thenextlvl.service.hologram.action;

import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.hologram.Hologram;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

/**
 * A click of a player on a hologram.
 *
 * @param hologram the hologram
 * @param player   the player
 * @param type     how the player clicked
 * @param page     the index of the page the player clicked, 0 if the hologram has no pages
 * @param line     the index of the line the player clicked, or {@code null} if the plugin does not tell
 * @since 3.0.0
 */
public record HologramClick(Hologram hologram, Player player, ClickType type, int page, @Nullable Integer line) {
}
