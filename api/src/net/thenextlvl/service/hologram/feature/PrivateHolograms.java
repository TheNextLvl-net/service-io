package net.thenextlvl.service.hologram.feature;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.Collection;
import java.util.List;

/**
 * Supported by {@link net.thenextlvl.service.hologram.HologramController controllers} that can create holograms for
 * certain players.
 * <pre>{@code
 * Services.require(HologramController.class).require(PrivateHolograms.class)
 *         .createPrivateHologram("quest", location, List.of(player), List.of(HologramLine.text(text)))
 *         .fork();
 * }</pre>
 * To only show another name or number to each player, a placeholder of PlaceholderAPI in the text of one hologram is
 * enough, and much cheaper than a hologram for each player.
 *
 * @since 3.0.0
 */
public interface PrivateHolograms extends Feature {
    /**
     * Creates a hologram, like {@link net.thenextlvl.service.hologram.HologramController#createHologram(String,
     * Location, List)}, which nobody but the viewers sees at any time. It has
     * {@link net.thenextlvl.service.feature.Viewers Viewers}, which can be changed later.
     *
     * @param name     the name
     * @param location the location
     * @param viewers  the players who see the hologram
     * @param lines    the lines, from top to bottom
     * @return a lazy effect that produces the hologram
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Hologram> createPrivateHologram(
            String name, Location location, Collection<? extends Player> viewers, List<? extends HologramLine> lines
    );
}
