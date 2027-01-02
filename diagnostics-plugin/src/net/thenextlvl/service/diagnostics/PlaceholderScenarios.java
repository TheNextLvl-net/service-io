package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.Scope;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.placeholder.PlaceholderController;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Asks a placeholder plugin for placeholders of ServiceIO, written like in PlaceholderAPI and as a tag.
 */
final class PlaceholderScenarios {
    private PlaceholderScenarios() {
    }

    static @Unmodifiable List<Scenario> create(
            final String subject, final PlaceholderController controller, final Players players
    ) {
        final var requirement = players.requirement();
        return List.of(
                Scenario.builder(subject, "replaces a placeholder")
                        .description("Asks for a placeholder that needs no player")
                        .readOnly()
                        .step("parse", scope -> Effect.of(() -> parse(scope, controller, null, "version")))
                        .build(),
                Scenario.builder(subject, "replaces a placeholder about a player")
                        .description("Asks for the display name of an online player")
                        .readOnly()
                        .requires(requirement)
                        .step("parse", scope -> {
                            final var player = scope.get(requirement);
                            return Effect.on(PaperEffects.entity(player), () -> {
                                final var parsed = parse(scope, controller, player, "displayname");
                                Expect.that(
                                        parsed.contains(
                                                PlainTextComponentSerializer.plainText().serialize(player.displayName())
                                        ),
                                        "the display name is missing in: " + parsed
                                );
                                return parsed;
                            });
                        })
                        .build()
        );
    }

    private static String parse(
            final Scope scope, final PlaceholderController controller,
            final @Nullable Player player, final String placeholder
    ) {
        final var text = "%serviceio_" + placeholder + "% <serviceio_" + placeholder + ">";
        final var tags = TagResolver.builder();
        final var prepared = controller.prepare(text, player, null, tags);
        final var parsed = PlainTextComponentSerializer.plainText().serialize(player != null
                ? MiniMessage.miniMessage().deserialize(prepared, player, tags.build())
                : MiniMessage.miniMessage().deserialize(prepared, tags.build()));
        Expect.that(!parsed.equals(text), "no placeholder was replaced in: " + text);
        scope.note(parsed);
        return parsed;
    }
}
