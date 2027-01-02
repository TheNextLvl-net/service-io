package net.thenextlvl.service.hologram;

import org.bukkit.Color;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.Display.Brightness;
import org.bukkit.entity.TextDisplay.TextAlignment;
import org.jetbrains.annotations.Contract;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * How a hologram looks. Start from {@link #DEFAULT} or the current style and change what is needed; the constructor
 * gets more parameters when there is more to style.
 *
 * @param billboard      how the hologram turns toward players
 * @param scale          the size, 1 on each axis by default
 * @param brightness     the light the hologram is shown with, or {@code null} for the light at its location
 * @param background     the color behind text, or {@code null} for the default of the game
 * @param shadowed       whether text has a shadow
 * @param seeThrough     whether text is visible through blocks
 * @param alignment      how several lines of text are aligned
 * @param textOpacity    how opaque text is, from 0 to 255
 * @param glowColor      the color of the outline, or {@code null} for none
 * @param viewDistance   from how many blocks away the hologram is visible, or {@code null} for the default of the plugin
 * @param lineWidth      the width in pixels at which text continues in the next line, or {@code null} for the default of the plugin
 * @param shadowRadius   the size of the shadow on the ground, 0 for none
 * @param shadowStrength how dark the shadow on the ground is, from 0 to 1
 * @see net.thenextlvl.service.hologram.feature.Styling
 * @since 3.0.0
 */
public record HologramStyle(
        Billboard billboard, Vector3fc scale, @Nullable Brightness brightness,
        @Nullable Color background, boolean shadowed, boolean seeThrough, TextAlignment alignment,
        int textOpacity, @Nullable Color glowColor, @Nullable Integer viewDistance, @Nullable Integer lineWidth,
        float shadowRadius, float shadowStrength
) {
    /**
     * The style of a new hologram.
     *
     * @since 3.0.0
     */
    public static final HologramStyle DEFAULT = new HologramStyle(
            Billboard.CENTER, new Vector3f(1), null, null, false, false, TextAlignment.CENTER,
            255, null, null, null, 0, 1
    );

    /**
     * Creates a style.
     *
     * @throws IllegalArgumentException if the opacity is not between 0 and 255, the line width not positive or the view
     *                                  distance negative
     * @since 3.0.0
     */
    public HologramStyle {
        scale = new Vector3f(scale);
        if (textOpacity < 0 || textOpacity > 255)
            throw new IllegalArgumentException("Opacity must be between 0 and 255: " + textOpacity);
        if (lineWidth != null && lineWidth < 1)
            throw new IllegalArgumentException("Line width must be positive: " + lineWidth);
        if (viewDistance != null && viewDistance < 0)
            throw new IllegalArgumentException("View distance must not be negative: " + viewDistance);
    }

    /**
     * Returns this style with another billboard.
     *
     * @param billboard how the hologram turns toward players
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withBillboard(final Billboard billboard) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another size.
     *
     * @param scale the size
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withScale(final Vector3fc scale) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another brightness.
     *
     * @param brightness the light, or {@code null} for the light at the location
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withBrightness(final @Nullable Brightness brightness) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another background.
     *
     * @param background the color behind text, or {@code null} for the default of the game
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withBackground(final @Nullable Color background) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with or without a text shadow.
     *
     * @param shadowed whether text has a shadow
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withShadowed(final boolean shadowed) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with text that is visible through blocks or not.
     *
     * @param seeThrough whether text is visible through blocks
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withSeeThrough(final boolean seeThrough) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another text alignment.
     *
     * @param alignment how several lines of text are aligned
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withAlignment(final TextAlignment alignment) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another size.
     *
     * @param scale the size on each axis
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withScale(final float scale) {
        return withScale(new Vector3f(scale));
    }

    /**
     * Returns this style with another text opacity.
     *
     * @param textOpacity how opaque text is, from 0 to 255
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withTextOpacity(final int textOpacity) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another outline.
     *
     * @param glowColor the color of the outline, or {@code null} for none
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withGlowColor(final @Nullable Color glowColor) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another view distance.
     *
     * @param viewDistance the distance in blocks, or {@code null} for the default of the plugin
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withViewDistance(final @Nullable Integer viewDistance) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another line width.
     *
     * @param lineWidth the width in pixels, or {@code null} for the default of the plugin
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public HologramStyle withLineWidth(final @Nullable Integer lineWidth) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }

    /**
     * Returns this style with another shadow on the ground.
     *
     * @param shadowRadius   the size of the shadow, 0 for none
     * @param shadowStrength how dark the shadow is, from 0 to 1
     * @return the new style
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    public HologramStyle withShadow(final float shadowRadius, final float shadowStrength) {
        return new HologramStyle(billboard, scale, brightness, background, shadowed, seeThrough, alignment,
                textOpacity, glowColor, viewDistance, lineWidth, shadowRadius, shadowStrength);
    }
}
