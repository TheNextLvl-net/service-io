package net.thenextlvl.service.placeholder;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

/**
 * Text that an administrator wrote with MiniMessage tags or color codes, such as a prefix.
 * <p>
 * Placeholder plugins that work with strings get the text as it was written. As a component, its tags and color codes
 * are applied. Never use this for text that players can choose, since they could add click events to it.
 *
 * @param text the text
 * @since 3.0.0
 */
public record FormattedText(String text) implements ComponentLike {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.AMPERSAND_CHAR)
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    @Override
    public Component asComponent() {
        final var miniMessage = MiniMessage.miniMessage();
        final var codes = text.replace(
                LegacyComponentSerializer.SECTION_CHAR, LegacyComponentSerializer.AMPERSAND_CHAR
        );
        if (codes.indexOf(LegacyComponentSerializer.AMPERSAND_CHAR) == -1) return miniMessage.deserialize(text);
        return miniMessage.deserialize(miniMessage.serialize(LEGACY.deserialize(codes)).replace("\\<", "<"));
    }
}
