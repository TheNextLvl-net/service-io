package net.thenextlvl.service.providers.decentholograms;

import eu.decentsoftware.holograms.api.utils.Common;
import eu.decentsoftware.holograms.api.utils.items.HologramItem;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.hologram.line.BlockLine;
import net.thenextlvl.service.hologram.line.EntityLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.TextLine;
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
        return !(line instanceof EntityLine(final var type)) || type.isSpawnable();
    }

    static List<HologramLine> read(final eu.decentsoftware.holograms.api.holograms.Hologram hologram, final int page) {
        final var lines = hologram.getPage(page);
        return lines == null ? List.of() : lines.getLines().stream().map(DecentLines::read).toList();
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

    /**
     * Describes the lines. Lines that are already there keep their description, which can say more than a line does,
     * such as an animation.
     */
    static List<String> write(final List<eu.decentsoftware.holograms.api.holograms.HologramLine> existing, final List<? extends HologramLine> lines) {
        final var known = new HashMap<HologramLine, String>();
        existing.forEach(line -> known.putIfAbsent(read(line), line.getContent()));
        return lines.stream().flatMap(line -> known.containsKey(line) ? Stream.of(known.get(line)) : write(line)).toList();
    }

    private static Stream<String> write(final HologramLine line) {
        if (!canDisplay(line)) throw new UnsupportedOperationException("DecentHolograms cannot display " + line);
        return switch (line) {
            case final TextLine text -> text.split().stream().map(part -> WRITER.serialize(part.text()));
            case ItemLine(final var item) -> Stream.of("#ICON:" + HologramItem.fromItemStack(item).getContent());
            case BlockLine(final var block) -> Stream.of("#HEAD:" + block.getMaterial().name());
            case EntityLine(final var type) -> Stream.of("#ENTITY:" + type.name());
        };
    }
}
