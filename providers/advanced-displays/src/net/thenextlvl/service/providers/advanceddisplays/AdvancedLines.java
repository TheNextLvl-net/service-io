package net.thenextlvl.service.providers.advanceddisplays;

import me.lucaaa.advanceddisplays.api.displays.BaseEntity;
import me.lucaaa.advanceddisplays.api.displays.BlockDisplay;
import me.lucaaa.advanceddisplays.api.displays.EntityDisplay;
import me.lucaaa.advanceddisplays.api.displays.ItemDisplay;
import me.lucaaa.advanceddisplays.api.displays.TextDisplay;
import me.lucaaa.advanceddisplays.api.displays.enums.DisplayType;
import me.lucaaa.advanceddisplays.api.util.ComponentSerializer;
import me.lucaaa.advanceddisplays.displays.ADBaseEntity;
import me.lucaaa.advanceddisplays.managers.DisplaysManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.hologram.line.BlockLine;
import net.thenextlvl.service.hologram.line.EntityLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.PagedLine;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Translates between lines and the displays of AdvancedDisplays, which show either text or one item, block or entity. A
 * display with several texts shows one after the other, which is a paged line.
 */
@NullMarked
final class AdvancedLines {
    private static final long TICK = 50;
    /**
     * The name of the text the plugin shows if there is none.
     */
    private static final Set<String> NO_TEXT = Set.of("empty");

    private AdvancedLines() {
    }

    static boolean canDisplay(final List<? extends HologramLine> lines) {
        if (!lines.stream().allMatch(line -> line.settings().equals(LineSettings.DEFAULT))) return false;
        return lines.stream().allMatch(TextLine.class::isInstance) || lines.size() == 1 && switch (lines.getFirst()) {
            case final PagedLine paged -> paged.pages().stream().allMatch(page -> page instanceof TextLine
                    && page.settings().equals(LineSettings.DEFAULT));
            case EntityLine(final var type, final var ignored) -> canDisplay(type);
            default -> true;
        };
    }

    private static boolean canDisplay(final EntityType type) {
        return !DisplaysManager.FORBIDDEN_ENTITIES.contains(type);
    }

    static ADBaseEntity create(
            final DisplaysManager manager, final String name, final Location location, final List<HologramLine> lines
    ) {
        final var display = switch (lines.isEmpty() ? null : lines.getFirst()) {
            case final ItemLine ignored ->
                    manager.createDisplay(DisplayType.ITEM, location, name, Material.STONE, false);
            case BlockLine(final var block, final var ignored) ->
                    manager.createDisplay(DisplayType.BLOCK, location, name, block, false);
            case EntityLine(final var type, final var ignored) ->
                    manager.createDisplay(DisplayType.ENTITY, location, name, type, false);
            case null, default -> manager.createDisplay(DisplayType.TEXT, location, name, "", false);
        };
        if (display instanceof final TextDisplay text) {
            text.setShadowed(false);
            text.setSeeThrough(false);
        }
        write(display, lines);
        return display;
    }

    static @Unmodifiable List<HologramLine> read(final BaseEntity display) {
        return switch (display) {
            case final TextDisplay text -> read(text);
            case final ItemDisplay item -> List.of(HologramLine.item(item.getItem()));
            case final BlockDisplay block -> List.of(HologramLine.block(block.getBlock()));
            case final EntityDisplay entity -> List.of(HologramLine.entity(entity.getEntityType()));
            default -> List.of();
        };
    }

    private static List<HologramLine> read(final TextDisplay display) {
        final var texts = display.getText();
        if (texts.keySet().equals(NO_TEXT)) return List.of();
        final var pages = texts.values().stream().map(AdvancedLines::read).toList();
        if (pages.size() > 1 && display.getAnimationTime() > 0)
            return List.of(new PagedLine(pages, Duration.ofMillis(display.getAnimationTime() * TICK)));
        return pages.isEmpty() || pages.getFirst().text().equals(Component.empty())
                ? List.of()
                : List.copyOf(pages.getFirst().split());
    }

    private static TextLine read(final String text) {
        return new TextLine(ComponentSerializer.deserialize(text));
    }

    static void write(final BaseEntity display, final List<HologramLine> lines) {
        if (canDisplay(lines)) switch (display) {
            case final TextDisplay text when lines.stream().allMatch(TextLine.class::isInstance) -> {
                setTexts(text, List.of(new TextLine(Component.join(JoinConfiguration.newlines(),
                        lines.stream().map(line -> ((TextLine) line).text()).toList()))));
                return;
            }
            case final TextDisplay text when lines.getFirst() instanceof final PagedLine paged -> {
                text.setAnimationTime(
                        Math.toIntExact(Math.max(1, Math.round((double) paged.interval().toMillis() / TICK)))
                );
                setTexts(text, paged.pages());
                return;
            }
            case final ItemDisplay item when !lines.isEmpty() && lines.getFirst() instanceof ItemLine(
                    final var stack, final var ignored
            ) -> {
                item.setItem(stack.clone());
                return;
            }
            case final BlockDisplay block when !lines.isEmpty() && lines.getFirst() instanceof BlockLine(
                    final var state, final var ignored
            ) -> {
                block.setBlock(state);
                return;
            }
            case final EntityDisplay entity when !lines.isEmpty() && lines.getFirst() instanceof EntityLine(
                    final var type, final var ignored
            ) -> {
                if (entity.getEntityType() != type) entity.setEntityType(type);
                return;
            }
            default -> {
            }
        }
        throw new UnsupportedOperationException(
                "A display of AdvancedDisplays shows either text or one item, block or entity"
                        + " and cannot switch between them; this one shows a " + display.getType()
        );
    }

    private static void setTexts(final TextDisplay display, final List<? extends HologramLine> pages) {
        final var known = new HashMap<TextLine, String>();
        display.getText().values().stream().flatMap(text -> Stream.of(text.split("\n")))
                .forEach(line -> known.putIfAbsent(read(line), line));
        final var texts = new LinkedHashMap<String, String>();
        pages.forEach(page -> texts.put("animation" + (texts.size() + 1), write((TextLine) page, known)));
        display.setAnimatedText(texts);
    }

    /**
     * Writes the text of a page. Lines that are already there keep their description, which can say more than a line does, such
     * as a gradient, unless it changes how the lines next to it look.
     */
    private static String write(final TextLine page, final Map<TextLine, String> known) {
        final var text = page.split().stream().map(line -> known.containsKey(line) ? known.get(line) : write(line))
                .collect(Collectors.joining("\n"));
        return read(text).equals(page) ? text : write(page);
    }

    private static String write(final TextLine line) {
        return MiniMessage.miniMessage().serialize(line.text());
    }
}
