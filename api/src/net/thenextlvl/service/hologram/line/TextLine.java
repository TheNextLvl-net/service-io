package net.thenextlvl.service.hologram.line;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.Style;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * A line of text. Text with line breaks can become several lines.
 * <p>
 * The text is flattened to parts next to each other, so lines that look the same are equal.
 *
 * @param text     the text
 * @param settings what the line has besides its content
 * @since 3.0.0
 */
public record TextLine(Component text, LineSettings settings) implements HologramLine {
    /**
     * Creates a line of text.
     *
     * @since 3.0.0
     */
    public TextLine {
        text = join(parts(text, Style.empty()).toList());
    }

    /**
     * Creates a line with the default settings.
     *
     * @param text the text
     * @since 3.0.0
     */
    public TextLine(final Component text) {
        this(text, LineSettings.DEFAULT);
    }

    @Override
    public TextLine withSettings(final LineSettings settings) {
        return new TextLine(text, settings);
    }

    /**
     * Splits the text at its line breaks, for plugins whose lines cannot have any.
     *
     * @return one line for each line of the text, with the settings of this one
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    public List<TextLine> split() {
        final var lines = new ArrayList<List<Component>>();
        lines.add(new ArrayList<>());
        parts(text, Style.empty()).forEach(part -> {
            if (part instanceof final TextComponent string) {
                final var contents = string.content().split("\n", -1);
                for (var i = 0; i < contents.length; i++) {
                    if (i > 0) lines.add(new ArrayList<>());
                    lines.getLast().add(string.content(contents[i]));
                }
            } else lines.getLast().add(part);
        });
        return lines.stream().map(parts -> new TextLine(join(parts), settings)).toList();
    }

    /**
     * Returns the component and its children without their children, each with the style it inherits.
     */
    private static Stream<Component> parts(final Component component, final Style inherited) {
        final var style = component.style().merge(inherited, Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
        return Stream.concat(Stream.of(component.children(List.of()).style(style)),
                component.children().stream().flatMap(child -> parts(child, style)));
    }

    private static Component join(final List<Component> parts) {
        final var joined = new ArrayList<Component>();
        parts.forEach(part -> {
            if (part instanceof final TextComponent text) {
                if (text.content().isEmpty()) return;
                if (!joined.isEmpty()
                        && joined.getLast() instanceof final TextComponent last
                        && last.style().equals(text.style())) {
                    joined.set(joined.size() - 1, last.content(last.content() + text.content()));
                    return;
                }
            }
            joined.add(part);
        });
        return joined.size() == 1 ? joined.getFirst() : Component.empty().children(joined);
    }
}
