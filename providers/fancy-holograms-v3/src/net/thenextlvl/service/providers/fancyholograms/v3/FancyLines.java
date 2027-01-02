package net.thenextlvl.service.providers.fancyholograms.v3;

import com.fancyinnovations.fancyholograms.api.data.BlockHologramData;
import com.fancyinnovations.fancyholograms.api.data.HologramData;
import com.fancyinnovations.fancyholograms.api.data.ItemHologramData;
import com.fancyinnovations.fancyholograms.api.data.TextHologramData;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.hologram.line.BlockLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Location;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Translates between lines and the data of FancyHolograms, which holds either lines of MiniMessage text or one item or
 * block.
 */
@NullMarked
final class FancyLines {
    private static final MiniMessage READER = MiniMessage.miniMessage();
    private static final MiniMessage WRITER = MiniMessage.builder().strict(true).build();

    private FancyLines() {
    }

    static boolean canDisplay(final List<? extends HologramLine> lines) {
        return lines.stream().allMatch(line -> line.settings().equals(LineSettings.DEFAULT))
                && (lines.stream().allMatch(TextLine.class::isInstance)
                        || lines.size() == 1
                                && (lines.getFirst() instanceof ItemLine || lines.getFirst() instanceof BlockLine));
    }

    static HologramData create(final String name, final Location location, final List<HologramLine> lines) {
        final var data = switch (lines.isEmpty() ? null : lines.getFirst()) {
            case final ItemLine ignored -> new ItemHologramData(name, location);
            case final BlockLine ignored -> new BlockHologramData(name, location);
            case null, default -> new TextHologramData(name, location).setText(new ArrayList<>());
        };
        write(data, lines);
        return data;
    }

    static @Unmodifiable List<HologramLine> read(final HologramData data) {
        return switch (data) {
            case final TextHologramData text -> List.copyOf(read(text.getText()));
            case final ItemHologramData item -> List.of(HologramLine.item(item.getItemStack()));
            case final BlockHologramData block -> List.of(HologramLine.block(block.getBlock().createBlockData()));
            default -> List.of();
        };
    }

    static void write(final HologramData data, final List<HologramLine> lines) {
        if (canDisplay(lines)) switch (data) {
            case final TextHologramData text when lines.stream().allMatch(TextLine.class::isInstance) -> {
                text.setText(write(text.getText(), lines.stream().map(TextLine.class::cast).toList()));
                return;
            }
            case final ItemHologramData item when !lines.isEmpty() && lines.getFirst() instanceof ItemLine(
                    final var stack, final var ignored
            ) -> {
                item.setItemStack(stack);
                return;
            }
            case final BlockHologramData block when !lines.isEmpty() && lines.getFirst() instanceof BlockLine(
                    final var state, final var ignored
            ) -> {
                block.setBlock(state.getMaterial());
                return;
            }
            default -> {
            }
        }
        throw new UnsupportedOperationException("A FancyHolograms hologram shows either text or one item or block and"
                + " cannot switch between them; this one is of the type " + data.getType());
    }

    /**
     * Reads all lines at once, because a tag that is not closed continues in the next line.
     */
    private static List<TextLine> read(final List<String> text) {
        return text.isEmpty() ? List.of() : parse(String.join("\n", text));
    }

    private static List<TextLine> parse(final String text) {
        return new TextLine(READER.deserialize(text.replace('§', '&'))).split();
    }

    /**
     * Describes the lines. Lines that are already there keep their text, which can say more than a line does, such as a
     * gradient over a placeholder.
     */
    private static List<String> write(final List<String> existing, final List<TextLine> lines) {
        final var known = new HashMap<TextLine, String>();
        final var before = read(existing);
        if (before.size() == existing.size()) for (var i = 0; i < before.size(); i++) {
            if (parse(existing.get(i)).equals(List.of(before.get(i))))
                known.putIfAbsent(before.get(i), closed(existing.get(i)));
        }
        return lines.stream()
                .flatMap(line -> known.containsKey(line) ? Stream.of(known.get(line))
                        : line.split().stream().map(part -> WRITER.serialize(part.text())))
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Closes the tags of a line if they would continue in the next one.
     */
    private static String closed(final String line) {
        return parse(line + "\n.").getLast().equals(new TextLine(Component.text("."))) ? line : line + "<reset>";
    }
}
