package net.thenextlvl.service.providers.gholo;

import dev.geco.gholo.api.GHoloAPI;
import dev.geco.gholo.object.holo.GHolo;
import dev.geco.gholo.object.holo.GHoloData;
import dev.geco.gholo.object.holo.GHoloRow;
import dev.geco.gholo.object.holo.GHoloUpdateType;
import dev.geco.gholo.object.simple.SimpleVector;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.line.BlockLine;
import net.thenextlvl.service.hologram.line.EntityLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.PagedLine;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.inventory.ItemStack;
import org.joml.Vector3f;
import org.jspecify.annotations.NullMarked;

import java.util.HashMap;
import java.util.HashSet;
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
        return rows.stream().map(row -> read(row.getContent()).withSettings(settings(row))).toList();
    }

    private static LineSettings settings(final GHoloRow row) {
        final var offset = row.getRawOffset();
        final var style = GHoloStyles.read(row.getRawData());
        return new LineSettings(new Vector3f((float) offset.getX(), (float) offset.getY(), (float) offset.getZ()),
                style.equals(HologramStyle.DEFAULT) ? null : style, row.getRawData().getPermission());
    }

    static void apply(final GHolo holo, final List<Row> content) {
        final var rows = List.copyOf(holo.getRows());
        if (content.size() != rows.size())
            GHoloAPI.setAllHoloRowContent(holo, content.stream().map(Row::content).toList());
        else for (var i = 0; i < content.size(); i++) {
            if (!content.get(i).content().equals(rows.get(i).getContent()))
                GHoloAPI.updateHoloRowContent(rows.get(i), content.get(i).content());
        }
        final var written = holo.getRows();
        for (var i = 0; i < content.size(); i++) apply(written.get(i), content.get(i).settings());
    }

    /**
     * Shows other lines like {@link GHoloAPI} does, but without writing them to the database.
     */
    static void show(final GHolo holo, final List<Row> content) {
        final var rows = holo.getRows();
        for (var i = 0; i < content.size(); i++) {
            final var row = rows.get(i);
            final var updates = new HashSet<GHoloUpdateType>();
            if (!content.get(i).content().equals(row.getContent())) {
                row.setContent(GHoloAPI.getInstance().getTextFormatUtil().replaceSymbols(content.get(i).content()));
                GHoloAPI.getInstance().getHoloAnimationService().updateSubscriptionStatus(row);
                updates.add(GHoloUpdateType.CONTENT);
            }
            final var settings = content.get(i).settings();
            if (!settings.equals(settings(row))) {
                row.setOffset(offset(settings)).setData(data(row, settings));
                updates.addAll(GHoloStyles.UPDATES);
                updates.add(GHoloUpdateType.LOCATION);
                updates.add(GHoloUpdateType.PERMISSION);
            }
            final var shown = row.getHoloRowContent();
            if (shown != null) updates.forEach(shown::publishUpdate);
        }
    }

    private static SimpleVector offset(final LineSettings settings) {
        return new SimpleVector(settings.offset().x(), settings.offset().y(), settings.offset().z());
    }

    private static GHoloData data(final GHoloRow row, final LineSettings settings) {
        final var style = settings.style() != null ? settings.style() : HologramStyle.DEFAULT;
        return GHoloStyles.write(row.getData(), style).setPermission(settings.viewPermission());
    }

    private static void apply(final GHoloRow row, final LineSettings settings) {
        final var before = settings(row);
        if (settings.equals(before)) return;
        if (!settings.offset().equals(before.offset())) GHoloAPI.updateHoloRowOffset(row, offset(settings));
        GHoloAPI.updateHoloRowData(row, data(row, settings));
        final var content = row.getHoloRowContent();
        if (content == null) return;
        content.publishUpdate(GHoloUpdateType.LOCATION);
        content.publishUpdate(GHoloUpdateType.PERMISSION);
        GHoloStyles.UPDATES.forEach(content::publishUpdate);
    }

    /**
     * How GHolo describes a line.
     */
    record Row(String content, LineSettings settings) {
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
    static List<Row> write(final List<GHoloRow> existing, final List<HologramLine> lines) {
        final var known = new HashMap<HologramLine, String>();
        existing.forEach(row -> known.putIfAbsent(read(row.getContent()), row.getContent()));
        return lines.stream().flatMap(line -> {
            final var plain = line.withSettings(LineSettings.DEFAULT);
            return (known.containsKey(plain) ? Stream.of(known.get(plain)) : write(line)).map(content -> new Row(content, line.settings()));
        }).toList();
    }

    private static Stream<String> write(final HologramLine line) {
        return switch (line) {
            case final TextLine text -> text.split().stream().map(part -> escape(WRITER.serialize(part.text())));
            case ItemLine(final var item, final var ignored) -> Stream.of("item:" + item.getType().key().asString());
            case BlockLine(final var block, final var ignored) ->
                    Stream.of("block:" + block.getMaterial().key().asString());
            case final PagedLine ignored ->
                    throw new IllegalStateException("The pages of a line are written one by one");
            case EntityLine(final var type, final var ignored) -> Stream.of("entity:" + type.key().asString());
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
