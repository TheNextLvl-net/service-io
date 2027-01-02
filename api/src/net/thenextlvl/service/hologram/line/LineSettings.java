package net.thenextlvl.service.hologram.line;

import net.thenextlvl.service.hologram.HologramStyle;
import org.jetbrains.annotations.Contract;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * What a line has besides its content. Not every plugin supports all of it, which
 * {@link net.thenextlvl.service.hologram.HologramController#canDisplay(java.util.List)} tells.
 *
 * @param offset         how far the line is moved from its usual place
 * @param style          how the line looks, or {@code null} to look like the hologram
 * @param viewPermission the permission required to see the line, or {@code null} for none
 * @since 3.0.0
 */
public record LineSettings(Vector3fc offset, @Nullable HologramStyle style, @Nullable String viewPermission) {
    /**
     * The settings of a new line, which every plugin supports.
     *
     * @since 3.0.0
     */
    public static final LineSettings DEFAULT = new LineSettings(new Vector3f(), null, null);

    /**
     * Creates settings.
     *
     * @since 3.0.0
     */
    public LineSettings {
        offset = new Vector3f(offset);
    }

    /**
     * Returns these settings with another offset.
     *
     * @param offset how far the line is moved
     * @return the new settings
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public LineSettings withOffset(final Vector3fc offset) {
        return new LineSettings(offset, style, viewPermission);
    }

    /**
     * Returns these settings with another style.
     *
     * @param style how the line looks, or {@code null} to look like the hologram
     * @return the new settings
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public LineSettings withStyle(final @Nullable HologramStyle style) {
        return new LineSettings(offset, style, viewPermission);
    }

    /**
     * Returns these settings with another view permission.
     *
     * @param permission the permission required to see the line, or {@code null} for none
     * @return the new settings
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public LineSettings withViewPermission(final @Nullable String permission) {
        return new LineSettings(offset, style, permission);
    }
}
