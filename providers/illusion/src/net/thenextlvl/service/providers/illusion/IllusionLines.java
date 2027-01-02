package net.thenextlvl.service.providers.illusion;

import me.filoghost.holographicdisplays.api.hologram.Hologram;
import me.filoghost.holographicdisplays.api.hologram.HologramLines;
import me.filoghost.holographicdisplays.plugin.config.InternalHologramLineParser;
import me.filoghost.holographicdisplays.plugin.config.InternalHologramLoadException;
import me.filoghost.holographicdisplays.plugin.internal.hologram.InternalHologram;
import me.filoghost.holographicdisplays.plugin.internal.hologram.InternalHologramLine;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.stream.Stream;

/**
 * Translates between lines and the strings Illusion describes them with.
 */
@NullMarked
final class IllusionLines {
    private static final String ICON = "icon:";
    private static final LegacyComponentSerializer WRITER = LegacyComponentSerializer.builder()
            .character('&')
            .hexColors()
            .build();
    private static final LegacyComponentSerializer READER = LegacyComponentSerializer.builder()
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private IllusionLines() {
    }

    static boolean canDisplay(final HologramLine line) {
        return (line instanceof TextLine || line instanceof ItemLine) && line.settings().equals(LineSettings.DEFAULT);
    }

    static @Unmodifiable List<HologramLine> read(final InternalHologram hologram) {
        return hologram.getLines().stream().map(IllusionLines::read).toList();
    }

    /**
     * Reads a line by letting it add itself to a hologram that only remembers it. The lines Illusion shows can only be read
     * on the main thread, and those it describes have no getters.
     */
    private static HologramLine read(final InternalHologramLine line) {
        final var lines = new ArrayList<HologramLine>();
        final var recorder = record(HologramLines.class, (method, arguments) -> {
            if (method.equals("appendText")) lines.add(HologramLine.text(READER.deserialize((String) arguments[0])));
            if (method.equals("appendItem")) lines.add(HologramLine.item(((ItemStack) arguments[0]).clone()));
            return null;
        });
        line.appendTo(record(Hologram.class, (method, arguments) -> method.equals("getLines") ? recorder : null));
        return lines.isEmpty() ? HologramLine.text(Component.empty()) : lines.getFirst();
    }

    private static <T> T record(final Class<T> type, final BiFunction<String, Object[], @Nullable Object> calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, arguments) -> calls.apply(method.getName(), arguments)));
    }

    /**
     * Returns how the lines of a hologram are described, which can say more than a line does, such as an animation.
     */
    static Map<HologramLine, InternalHologramLine> known(final InternalHologram hologram) {
        final var known = new HashMap<HologramLine, InternalHologramLine>();
        hologram.getLines().forEach(line -> known.putIfAbsent(read(line), line));
        return known;
    }

    /**
     * Describes the lines. Lines that are already known keep their description.
     */
    static @Unmodifiable List<InternalHologramLine> write(
            final Map<HologramLine, InternalHologramLine> known, final List<HologramLine> lines
    ) {
        lines.stream().filter(line -> !canDisplay(line)).findFirst().ifPresent(line -> {
            throw new UnsupportedOperationException("Illusion cannot display " + line);
        });
        return lines.stream()
                .flatMap(line -> known.containsKey(line) ? Stream.of(known.get(line))
                        : write(line).map(IllusionLines::parse))
                .toList();
    }

    private static Stream<String> write(final HologramLine line) {
        return switch (line) {
            case final TextLine text -> text.split().stream().map(part -> writeText(part.text()));
            case ItemLine(final var item, final var ignored) -> Stream.of(ICON + " " + writeItem(item));
            default -> throw new UnsupportedOperationException("Illusion cannot display " + line);
        };
    }

    private static String writeText(final Component text) {
        final var written = WRITER.serialize(text);
        return written.toLowerCase(Locale.ROOT).startsWith(ICON) ? "&r" + written : written;
    }

    private static String writeItem(final ItemStack item) {
        final var type = item.getType().getKey().value();
        if (!item.hasItemMeta()) return type;
        final var components = item.getItemMeta().getAsComponentString();
        return components.equals("[]") ? type : type + components;
    }

    private static InternalHologramLine parse(final String line) {
        try {
            return InternalHologramLineParser.parseLine(line);
        } catch (final InternalHologramLoadException e) {
            throw new IllegalArgumentException("Illusion cannot read the line " + line, e);
        }
    }
}
