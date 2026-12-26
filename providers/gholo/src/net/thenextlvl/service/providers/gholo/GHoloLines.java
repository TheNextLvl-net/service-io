package net.thenextlvl.service.providers.gholo;

import dev.geco.gholo.api.GHoloAPI;
import dev.geco.gholo.object.holo.GHoloRow;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.hologram.line.BlockLine;
import net.thenextlvl.service.hologram.line.EntityLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NullMarked;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Translates between lines and the strings GHolo describes its rows with.
 */
@NullMarked
final class GHoloLines {
    private static final MiniMessage WRITER = MiniMessage.builder().strict(true).build();
    private static final Set<String> PREFIXES = Set.of("entity", "block", "item", "itemstack");

    private GHoloLines() {
    }

    static List<HologramLine> read(final List<GHoloRow> rows) {
        return rows.stream().map(row -> read(row.getContent())).toList();
    }

    private static HologramLine read(final String content) {
        final var parts = content.split(":", 2);
        final var value = parts.length == 2 ? parts[1].toLowerCase(Locale.ROOT) : "";
        final Optional<HologramLine> line = switch (parts[0].toLowerCase(Locale.ROOT)) {
            case "entity" ->
                    Optional.ofNullable(NamespacedKey.fromString(value)).map(Registry.ENTITY_TYPE::get).map(HologramLine::entity);
            case "block" -> Optional.ofNullable(Material.matchMaterial(value)).filter(Material::isBlock)
                    .map(block -> HologramLine.block(block.createBlockData()));
            case "item", "itemstack" -> Optional.ofNullable(Material.matchMaterial(value)).filter(Material::isItem)
                    .map(item -> HologramLine.item(ItemStack.of(item)));
            default -> Optional.empty();
        };
        return line.orElseGet(() -> HologramLine.text(text(content)));
    }

    private static Component text(final String content) {
        final var text = GHoloAPI.getInstance().getTextFormatUtil().toFormattedComponent(content);
        return text instanceof final Component component ? component : Component.text(content);
    }

    /**
     * Describes the lines. Lines that are already there keep their description, which can say more than a line does,
     * such as an animation.
     */
    static List<String> write(final List<GHoloRow> existing, final List<HologramLine> lines) {
        final var known = new HashMap<HologramLine, String>();
        existing.forEach(row -> known.putIfAbsent(read(row.getContent()), row.getContent()));
        return lines.stream().flatMap(line -> known.containsKey(line) ? Stream.of(known.get(line)) : write(line)).toList();
    }

    private static Stream<String> write(final HologramLine line) {
        return switch (line) {
            case final TextLine text -> text.split().stream().map(part -> escape(WRITER.serialize(part.text())));
            case ItemLine(final var item) -> Stream.of("item:" + item.getType().key().asString());
            case BlockLine(final var block) -> Stream.of("block:" + block.getMaterial().key().asString());
            case EntityLine(final var type) -> Stream.of("entity:" + type.key().asString());
        };
    }

    /**
     * Keeps text such as {@code Item: 5} from being taken for an item.
     */
    private static String escape(final String text) {
        final var colon = text.indexOf(':');
        return colon >= 0 && PREFIXES.contains(text.substring(0, colon).toLowerCase(Locale.ROOT)) ? "<reset>" + text : text;
    }
}
