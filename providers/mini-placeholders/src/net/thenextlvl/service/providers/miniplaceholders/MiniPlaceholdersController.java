package net.thenextlvl.service.providers.miniplaceholders;

import io.github.miniplaceholders.api.MiniPlaceholders;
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
        expansion.getRelationalPlaceholders().forEach(placeholder -> builder.relationalPlaceholder(Player.class, placeholder,
                (player, other, arguments, context) -> tag(expansion.resolveRelational(placeholder, player, other, list(arguments)))));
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
    public String prepare(final String text, @Nullable final OfflinePlayer player, @Nullable final Player other, final TagResolver.Builder tags) {
        tags.resolvers(MiniPlaceholders.globalPlaceholders(), MiniPlaceholders.audiencePlaceholders());
        final var online = player != null ? player.getPlayer() : null;
        if (online != null && other != null) tags.resolver(new Relation(online, other));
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
     * Resolves placeholders about two players. MiniPlaceholders only does this for a text whose target is its own class.
     */
    private record Relation(Player player, Player other) implements TagResolver {
        @Override
        public @Nullable Tag resolve(final String name, final ArgumentQueue arguments, final Context context) {
            return placeholders().filter(placeholder -> placeholder.has(name)).findFirst().map(placeholder -> resolve(placeholder, arguments, context)).orElse(null);
        }

        private <A extends Audience> @Nullable Tag resolve(final RelationalPlaceholder<A> placeholder, final ArgumentQueue arguments, final Context context) {
            final @Nullable Class<A> type = placeholder.targetClass();
            if (type != null && !(type.isInstance(player) && type.isInstance(other))) return null;
            return placeholder.resolver().tag(cast(player), cast(other), arguments, context);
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
         * Finds all placeholders about two players. {@code Expansion#registeredRelationalPlaceholders} fails for
         * expansions without any.
         */
        private static Stream<RelationalPlaceholder<?>> placeholders() {
            return MiniPlaceholders.expansionsAvailable().stream()
                    .map(io.github.miniplaceholders.api.Expansion::relationalPlaceholders)
                    .flatMap(resolver -> resolver instanceof PlaceholderTagResolver(final var placeholders)
                            ? Stream.of(placeholders) : Stream.empty())
                    .flatMap(placeholder -> placeholder instanceof final RelationalPlaceholder<?> relational
                            ? Stream.of(relational) : Stream.empty());
        }
    }
}
