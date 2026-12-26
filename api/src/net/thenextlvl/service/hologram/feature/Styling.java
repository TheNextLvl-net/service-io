package net.thenextlvl.service.hologram.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.hologram.HologramStyle;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.function.UnaryOperator;

/**
 * Supported by {@link net.thenextlvl.service.hologram.Hologram holograms} whose look can be changed.
 * <pre>{@code
 * hologram.require(Styling.class).editStyle(style -> style.withScale(2).withShadowed(true)).fork();
 * }</pre>
 *
 * @since 3.0.0
 */
public interface Styling extends Feature {
    /**
     * Returns the style of the hologram.
     *
     * @return the style
     * @since 3.0.0
     */
    @Contract(pure = true)
    HologramStyle getStyle();

    /**
     * Changes the style of the hologram. What does not apply to its lines, such as a text shadow on a hologram that
     * shows an item, has no effect.
     *
     * @param change returns the new style for the current one; it runs on the thread that owns the hologram
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> editStyle(UnaryOperator<HologramStyle> change);
}
