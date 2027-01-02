package net.thenextlvl.service.providers.miniplaceholders;

import io.github.miniplaceholders.api.MiniPlaceholders;
import io.github.miniplaceholders.api.placeholder.AudiencePlaceholder;
import io.github.miniplaceholders.api.placeholder.Placeholder;
import io.github.miniplaceholders.api.placeholder.PlaceholderTagResolver;
import io.github.miniplaceholders.api.placeholder.RelationalPlaceholder;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.Context;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.thenextlvl.service.placeholder.Expansion;
import net.thenextlvl.service.placeholder.PlaceholderController;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

@NullMarked
public final class MiniPlaceholdersController implements PlaceholderController {
    private final Map<Expansion, io.github.miniplaceholders.api.Expansion> expansions = new ConcurrentHashMap<>();
    private final Plugin plugin;

    public MiniPlaceholdersController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "MiniPlaceholders";
    }

    @Override
    public boolean register(final Expansion expansion) {
        final var name = expansion.getName();
        if (MiniPlaceholders.expansionsAvailable().stream().anyMatch(other -> other.name().equalsIgnoreCase(name)))
            return false;
        final var meta = expansion.getPlugin().getPluginMeta();
        final var builder = io.github.miniplaceholders.api.Expansion.builder(name)
                .author(String.join(", ", meta.getAuthors()))
                .version(meta.getVersion());
        expansion.getGlobalPlaceholders().forEach(placeholder -> builder.globalPlaceholder(placeholder,
                (arguments, context) -> tag(expansion.resolve(placeholder, null, list(arguments)))));
        expansion.getPlayerPlaceholders().forEach(placeholder -> builder.audiencePlaceholder(Player.class, placeholder,
                (player, arguments, context) -> tag(expansion.resolve(placeholder, player, list(arguments)))));
        expansion.getRelationalPlaceholders().forEach(placeholder -> builder.relationalPlaceholder(Player.class,
                placeholder, (player, other, arguments, context) -> tag(
                        expansion.resolveRelational(placeholder, player, other, list(arguments))
                )));
        final var registered = builder.build();
        registered.register();
        expansions.put(expansion, registered);
        return true;
    }

    @Override
    public boolean unregister(final Expansion expansion) {
        final var registered = expansions.remove(expansion);
        if (registered == null || !registered.registered()) return false;
        registered.unregister();
        return true;
    }

    @Override
    public String prepare(
            final String text, @Nullable final OfflinePlayer player,
            @Nullable final Player other, final TagResolver.Builder tags
    ) {
        tags.resolver(new PlayerTags(player != null ? player.getPlayer() : null, other));
        return text;
    }

    private static @Nullable Tag tag(final Optional<ComponentLike> value) {
        return value.map(component -> Tag.selfClosingInserting(component.asComponent())).orElse(null);
    }

    private static List<String> list(final ArgumentQueue queue) {
        final var arguments = new ArrayList<String>();
        while (queue.hasNext()) arguments.add(queue.pop().value());
        return List.copyOf(arguments);
    }

    /**
     * Resolves placeholders about the given players. MiniPlaceholders itself takes the target of the parsed text, which
     * can be someone else.
     */
    private record PlayerTags(@Nullable Player player, @Nullable Player other) implements TagResolver {
        @Override
        public @Nullable Tag resolve(final String name, final ArgumentQueue arguments, final Context context) {
            return placeholders().filter(placeholder -> placeholder.has(name))
                    .map(placeholder -> Optional.ofNullable(resolve(placeholder, name, arguments, context)))
                    .flatMap(Optional::stream)
                    .findFirst().orElse(null);
        }

        private @Nullable Tag resolve(
                final Placeholder placeholder, final String name, final ArgumentQueue arguments, final Context context
        ) {
            return switch (placeholder) {
                case final AudiencePlaceholder<?> audience -> resolve(audience, arguments, context);
                case final RelationalPlaceholder<?> relational -> resolve(relational, arguments, context);
                default -> placeholder.resolve(name, arguments, context);
            };
        }

        private <A extends Audience> @Nullable Tag resolve(
                final AudiencePlaceholder<A> placeholder, final ArgumentQueue arguments, final Context context
        ) {
            if (player == null || !accepts(placeholder.targetClass(), player)) return null;
            return placeholder.resolver().tag(cast(player), arguments, context);
        }

        private <A extends Audience> @Nullable Tag resolve(
                final RelationalPlaceholder<A> placeholder, final ArgumentQueue arguments, final Context context
        ) {
            if (player == null || !accepts(placeholder.targetClass(), player)) return null;
            if (other == null || !accepts(placeholder.targetClass(), other)) return null;
            return placeholder.resolver().tag(cast(player), cast(other), arguments, context);
        }

        private static boolean accepts(@Nullable final Class<?> type, final Player player) {
            return type == null || type.isInstance(player);
        }

        @SuppressWarnings("unchecked")
        private static <A extends Audience> A cast(final Player player) {
            return (A) player;
        }

        @Override
        public boolean has(final String name) {
            return placeholders().anyMatch(placeholder -> placeholder.has(name));
        }

        /**
         * Finds all placeholders. The methods of an expansion that return them fail if it has none of a kind.
         */
        private static Stream<Placeholder> placeholders() {
            return MiniPlaceholders.expansionsAvailable().stream()
                    .flatMap(expansion -> Stream.of(expansion.globalPlaceholders(), expansion.audiencePlaceholders(),
                            expansion.relationalPlaceholders()))
                    .flatMap(resolver -> resolver instanceof PlaceholderTagResolver(final var placeholders)
                            ? Stream.of(placeholders)
                            : Stream.empty());
        }
    }
}
