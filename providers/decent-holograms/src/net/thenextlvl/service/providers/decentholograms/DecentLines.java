package net.thenextlvl.service.providers.decentholograms;

import eu.decentsoftware.holograms.api.DHAPI;
import eu.decentsoftware.holograms.api.DecentHologramsAPI;
import eu.decentsoftware.holograms.api.utils.Common;
import eu.decentsoftware.holograms.api.utils.items.HologramItem;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.hologram.line.BlockLine;
import net.thenextlvl.service.hologram.line.EntityLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.TextLine;
import org.joml.Vector3f;
import org.jspecify.annotations.NullMarked;

import java.util.HashMap;
import java.util.List;
import java.util.stream.Stream;

/**
 * Translates between lines and the strings DecentHolograms describes them with.
 */
@NullMarked
final class DecentLines {
    private static final LegacyComponentSerializer WRITER = LegacyComponentSerializer.builder().character('&').hexColors().build();
    private static final LegacyComponentSerializer READER = LegacyComponentSerializer.builder().hexColors().useUnusualXRepeatedCharacterHexFormat().build();

    private DecentLines() {
    }

    static boolean canDisplay(final HologramLine line) {
        return line.settings().style() == null && (!(line instanceof EntityLine(
                final var type, final var ignored
        )) || type.isSpawnable());
    }

    static List<HologramLine> read(final eu.decentsoftware.holograms.api.holograms.Hologram hologram, final int page) {
        final var lines = hologram.getPage(page);
        return lines == null ? List.of() : lines.getLines().stream().map(line -> read(line).withSettings(settings(line))).toList();
    }

    private static HologramLine read(final eu.decentsoftware.holograms.api.holograms.HologramLine line) {
        return switch (line.getType()) {
            case ICON -> HologramLine.item(line.getItem().parse(null));
            case HEAD, SMALLHEAD -> {
                final var item = line.getItem().parse(null);
                yield item.getType().isBlock() && !item.hasItemMeta()
                        ? HologramLine.block(item.getType().createBlockData()) : HologramLine.item(item);
            }
            case ENTITY -> HologramLine.entity(line.getEntity().getType());
            default -> HologramLine.text(READER.deserialize(Common.colorize(line.getContent())));
        };
    }

    private static LineSettings settings(final eu.decentsoftware.holograms.api.holograms.HologramLine line) {
        final var permission = line.getPermission();
        return new LineSettings(new Vector3f((float) line.getOffsetX(), (float) line.getOffsetY(), (float) line.getOffsetZ()),
                null, permission != null && !permission.isBlank() ? permission : null);
    }

    static void apply(final eu.decentsoftware.holograms.api.holograms.Hologram hologram, final int page, final List<Row> rows) {
        DHAPI.setHologramLines(hologram, page, rows.stream().map(Row::content).toList());
        final var lines = hologram.getPage(page).getLines();
        var changed = false;
        for (var i = 0; i < rows.size(); i++) {
            final var line = lines.get(i);
            final var settings = rows.get(i).settings();
            if (settings.equals(settings(line))) continue;
            line.setOffsetX(settings.offset().x());
            line.setOffsetY(settings.offset().y());
            line.setOffsetZ(settings.offset().z());
            line.setPermission(settings.viewPermission());
            changed = true;
        }
        if (!changed) return;
        hologram.getPage(page).realignLines();
        hologram.save();
        DecentHologramsAPI.get().getHologramManager().updateVisibility(hologram);
    }

    /**
     * How DecentHolograms describes a line.
     */
    record Row(String content, LineSettings settings) {
    }

    /**
     * Describes the lines. Lines that are already there keep their description, which can say more than a line does,
     * such as an animation.
     */
    static List<Row> write(final List<eu.decentsoftware.holograms.api.holograms.HologramLine> existing, final List<? extends HologramLine> lines) {
        final var known = new HashMap<HologramLine, String>();
        existing.forEach(line -> known.putIfAbsent(read(line), line.getContent()));
        return lines.stream().flatMap(line -> {
            final var plain = line.withSettings(LineSettings.DEFAULT);
            return (known.containsKey(plain) ? Stream.of(known.get(plain)) : write(line)).map(content -> new Row(content, line.settings()));
        }).toList();
    }

    private static Stream<String> write(final HologramLine line) {
        if (!canDisplay(line)) throw new UnsupportedOperationException("DecentHolograms cannot display " + line);
        return switch (line) {
            case final TextLine text -> text.split().stream().map(part -> WRITER.serialize(part.text()));
            case ItemLine(final var item, final var ignored) ->
                    Stream.of("#ICON:" + HologramItem.fromItemStack(item).getContent());
            case BlockLine(final var block, final var ignored) -> Stream.of("#HEAD:" + block.getMaterial().name());
            case EntityLine(final var type, final var ignored) -> Stream.of("#ENTITY:" + type.name());
        };
    }
}
