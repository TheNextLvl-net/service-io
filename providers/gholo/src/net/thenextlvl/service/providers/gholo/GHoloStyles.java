package net.thenextlvl.service.providers.gholo;

import dev.geco.gholo.object.holo.GHoloData;
import dev.geco.gholo.object.holo.GHoloUpdateType;
import dev.geco.gholo.object.simple.SimpleVector;
import net.thenextlvl.service.hologram.HologramStyle;
import org.bukkit.Color;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.Display.Brightness;
import org.bukkit.entity.TextDisplay.TextAlignment;
import org.joml.Vector3f;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Set;

/**
 * Translates between styles and the data of a GHolo hologram or row.
 */
@NullMarked
final class GHoloStyles {
    static final Set<GHoloUpdateType> UPDATES = Set.of(GHoloUpdateType.BILLBOARD, GHoloUpdateType.SCALE,
            GHoloUpdateType.BRIGHTNESS, GHoloUpdateType.BACKGROUND_COLOR, GHoloUpdateType.TEXT_SHADOW,
            GHoloUpdateType.SEE_THROUGH, GHoloUpdateType.TEXT_ALIGNMENT, GHoloUpdateType.TEXT_OPACITY,
            GHoloUpdateType.RANGE);

    private static final int DEFAULT_ALPHA = 0x40;

    private GHoloStyles() {
    }

    static HologramStyle read(final GHoloData data) {
        final var scale = data.getScale();
        final var opacity = Byte.toUnsignedInt(data.getTextOpacity());
        return HologramStyle.DEFAULT.withBillboard(Billboard.valueOf(data.getBillboard().toUpperCase(Locale.ROOT)))
                .withScale(new Vector3f((float) scale.getX(), (float) scale.getY(), (float) scale.getZ()))
                .withBrightness(data.getBrightness() != null ? new Brightness(data.getBrightness(), 15) : null)
                .withBackground(background(data.getBackgroundColor()))
                .withShadowed(data.getTextShadow()).withSeeThrough(data.getSeeThrough())
                .withAlignment(TextAlignment.valueOf(data.getTextAlignment().toUpperCase(Locale.ROOT)))
                .withTextOpacity(opacity == GHoloData.DEFAULT_TEXT_OPACITY ? 255 : opacity)
                .withViewDistance(data.getRange() == GHoloData.DEFAULT_RANGE ? null : (int) data.getRange());
    }

    static GHoloData write(final GHoloData data, final HologramStyle style) {
        return data.setBillboard(style.billboard().name().toLowerCase(Locale.ROOT))
                .setScale(new SimpleVector(style.scale().x(), style.scale().y(), style.scale().z()))
                .setBrightness(style.brightness() != null ? (byte) style.brightness().getBlockLight() : null)
                .setBackgroundColor(background(style.background())).setTextShadow(style.shadowed())
                .setSeeThrough(style.seeThrough()).setTextAlignment(style.alignment().name().toLowerCase(Locale.ROOT))
                .setTextOpacity(
                        style.textOpacity() == 255 ? GHoloData.DEFAULT_TEXT_OPACITY : (byte) style.textOpacity()
                )
                .setRange(style.viewDistance() != null ? style.viewDistance() : GHoloData.DEFAULT_RANGE);
    }

    /**
     * Reads a color such as {@code #FF0000} or, with its opacity at the end, {@code #FF000080}.
     */
    private static @Nullable Color background(@Nullable final String color) {
        if (color == null || color.equals(GHoloData.DEFAULT_BACKGROUND_COLOR)) return null;
        if (color.equalsIgnoreCase("transparent")) return Color.fromARGB(0);
        final var hex = color.startsWith("#") ? color.substring(1) : color;
        final var value = Integer.parseUnsignedInt(hex, 16);
        return hex.length() == 6
                ? Color.fromRGB(value).setAlpha(DEFAULT_ALPHA)
                : Color.fromRGB(value >>> 8).setAlpha(value & 0xFF);
    }

    private static String background(@Nullable final Color color) {
        return color == null
                ? GHoloData.DEFAULT_BACKGROUND_COLOR
                : "#%06X%02X".formatted(color.asRGB(), color.getAlpha());
    }
}
