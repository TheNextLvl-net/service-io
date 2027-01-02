package net.thenextlvl.service.hologram;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.thenextlvl.service.hologram.line.TextLine;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextLineTest {
    @Test
    void splitsAtLineBreaksAndKeepsTheStyle() {
        final var text = Component.text("one\ntwo ", NamedTextColor.RED)
                .append(Component.text("bold", null, TextDecoration.BOLD))
                .append(Component.newline())
                .append(Component.text("three", NamedTextColor.GOLD));
        assertEquals(List.of(
                new TextLine(Component.text("one", NamedTextColor.RED)),
                new TextLine(Component.text("two ", NamedTextColor.RED)
                        .append(Component.text("bold", null, TextDecoration.BOLD))),
                new TextLine(Component.text("three", NamedTextColor.GOLD))
        ), new TextLine(text).split());
    }

    @Test
    void keepsEmptyLines() {
        final var empty = new TextLine(Component.empty());
        assertEquals(List.of(empty), empty.split());
        assertEquals(
                List.of(empty, empty, new TextLine(Component.text("a"))), new TextLine(Component.text("\n\na")).split()
        );
    }
}
