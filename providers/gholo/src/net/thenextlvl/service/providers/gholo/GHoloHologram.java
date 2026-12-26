package net.thenextlvl.service.providers.gholo;

import dev.geco.gholo.api.GHoloAPI;
import dev.geco.gholo.object.holo.GHolo;
import dev.geco.gholo.object.holo.GHoloData;
import dev.geco.gholo.object.holo.GHoloRow;
import dev.geco.gholo.object.holo.GHoloUpdateType;
import dev.geco.gholo.object.simple.SimpleLocation;
import dev.geco.gholo.object.simple.SimpleVector;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.feature.ViewPermission;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.Display.Brightness;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay.TextAlignment;
import org.joml.Vector3f;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * A hologram of GHolo, which saves every change right away.
 */
@NullMarked
record GHoloHologram(GHolo holo) implements Hologram, ViewPermission, Styling {
    private static final int DEFAULT_ALPHA = 0x40;

    @Override
    public String getName() {
        return holo.getId();
    }

    @Override
    public Location getLocation() {
        final var location = holo.getRawLocation();
        return new Location(location.getWorld(), location.getX(), location.getY(), location.getZ());
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            final var before = getLocation();
            final var position = SimpleLocation.fromBukkitLocation(target);
            if (!before.equals(position)) GHoloAPI.updateHoloLocation(holo, position);
            return !before.equals(getLocation());
        });
    }

    @Override
    public List<HologramLine> getLines() {
        return GHoloLines.read(holo.getRows());
    }

    /**
     * {@inheritDoc}
     * <p>
     * Rows keep their own style and offset unless lines are added or removed.
     */
    @Override
    public Effect<Boolean> editLines(final Consumer<? super List<HologramLine>> change) {
        return change(() -> {
            final var before = getLines();
            final var lines = new ArrayList<>(before);
            change.accept(lines);
            if (lines.equals(before)) return false;
            final var rows = List.copyOf(holo.getRows());
            final var content = GHoloLines.write(rows, lines);
            if (content.size() != rows.size()) GHoloAPI.setAllHoloRowContent(holo, content);
            else for (var i = 0; i < content.size(); i++) {
                if (!content.get(i).equals(rows.get(i).getContent()))
                    GHoloAPI.updateHoloRowContent(rows.get(i), content.get(i));
            }
            return true;
        });
    }

    @Override
    public boolean canSee(final Player player) {
        return getViewPermission().map(player::hasPermission).orElse(true);
    }

    @Override
    public Optional<String> getViewPermission() {
        return Optional.ofNullable(holo.getRawData().getPermission());
    }

    @Override
    public Effect<Boolean> setViewPermission(@Nullable final String permission) {
        return change(() -> {
            if (getViewPermission().equals(Optional.ofNullable(permission))) return false;
            update(holo.getData().setPermission(permission), GHoloUpdateType.PERMISSION);
            return true;
        });
    }

    @Override
    public HologramStyle getStyle() {
        final var data = holo.getRawData();
        final var scale = data.getScale();
        return new HologramStyle(
                Billboard.valueOf(data.getBillboard().toUpperCase(Locale.ROOT)),
                new Vector3f((float) scale.getX(), (float) scale.getY(), (float) scale.getZ()),
                data.getBrightness() != null ? new Brightness(data.getBrightness(), 15) : null,
                background(data.getBackgroundColor()), data.getTextShadow(), data.getSeeThrough(),
                TextAlignment.valueOf(data.getTextAlignment().toUpperCase(Locale.ROOT))
        );
    }

    /**
     * {@inheritDoc}
     * <p>
     * GHolo only stores the block light, the sky light is always 15.
     */
    @Override
    public Effect<Boolean> editStyle(final UnaryOperator<HologramStyle> change) {
        return change(() -> {
            final var before = getStyle();
            final var style = change.apply(before);
            final var data = holo.getData().setBillboard(style.billboard().name().toLowerCase(Locale.ROOT))
                    .setScale(new SimpleVector(style.scale().x(), style.scale().y(), style.scale().z()))
                    .setBrightness(style.brightness() != null ? (byte) style.brightness().getBlockLight() : null)
                    .setBackgroundColor(background(style.background())).setTextShadow(style.shadowed())
                    .setSeeThrough(style.seeThrough()).setTextAlignment(style.alignment().name().toLowerCase(Locale.ROOT));
            if (data.toString().equals(holo.getRawData().toString())) return false;
            update(data, GHoloUpdateType.BILLBOARD, GHoloUpdateType.SCALE, GHoloUpdateType.BRIGHTNESS, GHoloUpdateType.BACKGROUND_COLOR,
                    GHoloUpdateType.TEXT_SHADOW, GHoloUpdateType.SEE_THROUGH, GHoloUpdateType.TEXT_ALIGNMENT);
            return !before.equals(getStyle());
        });
    }

    /**
     * Reads a color such as {@code #FF0000} or, with its opacity at the end, {@code #FF000080}.
     */
    private static @Nullable Color background(@Nullable final String color) {
        if (color == null || color.equals(GHoloData.DEFAULT_BACKGROUND_COLOR)) return null;
        if (color.equalsIgnoreCase("transparent")) return Color.fromARGB(0);
        final var hex = color.startsWith("#") ? color.substring(1) : color;
        final var value = Integer.parseUnsignedInt(hex, 16);
        return hex.length() == 6 ? Color.fromRGB(value).setAlpha(DEFAULT_ALPHA) : Color.fromRGB(value >>> 8).setAlpha(value & 0xFF);
    }

    private static String background(@Nullable final Color color) {
        return color == null ? GHoloData.DEFAULT_BACKGROUND_COLOR : "#%06X%02X".formatted(color.asRGB(), color.getAlpha());
    }

    private void update(final GHoloData data, final GHoloUpdateType... types) {
        GHoloAPI.updateHoloData(holo, data);
        holo.getRows().stream().map(GHoloRow::getHoloRowContent).filter(Objects::nonNull)
                .forEach(content -> List.of(types).forEach(content::publishUpdate));
    }

    private Effect<Boolean> change(final Supplier<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change::get));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(holo) ? Optional.of(type.cast(holo)) : Optional.empty();
    }
}
