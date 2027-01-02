package net.thenextlvl.service.providers.placeholderapi;

import me.clip.placeholderapi.PlaceholderAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.thenextlvl.service.placeholder.Expansion;
import net.thenextlvl.service.placeholder.PlaceholderController;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@NullMarked
public final class PlaceholderApiController implements PlaceholderController {
    private static final Pattern PLACEHOLDER = Pattern.compile("%([^%\\s_]+)_([^%]*)%");
    private static final String RELATIONAL = "rel";

    /**
     * Matches a tag whose arguments are used as they are, or a placeholder.
     */
    private static final Pattern TOKEN = Pattern.compile(
            "<(?:click|insert|insertion):(?:'(?:\\\\.|[^'\\\\])*+'|\"(?:\\\\.|[^\"\\\\])*+\"|[^'\">])*+>|"
                    + PLACEHOLDER.pattern(),
            Pattern.CASE_INSENSITIVE
    );

    /**
     * Matches values that cannot end the argument of a tag.
     */
    private static final Pattern ARGUMENT = Pattern.compile("[^<>'\":\\\\]*");

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.AMPERSAND_CHAR)
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private final Map<String, RegisteredExpansion> expansions = new ConcurrentHashMap<>();
    private final Plugin plugin;

    public PlaceholderApiController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "PlaceholderAPI";
    }

    @Override
    public boolean register(final Expansion expansion) {
        if (PlaceholderAPI.isRegistered(expansion.getName())) return false;
        final var registered = new RegisteredExpansion(expansion);
        if (!registered.register()) return false;
        expansions.put(expansion.getName(), registered);
        return true;
    }

    @Override
    public boolean unregister(final Expansion expansion) {
        final var registered = expansions.get(expansion.getName());
        if (registered == null || registered.getExpansion() != expansion) return false;
        expansions.remove(expansion.getName(), registered);
        return plugin.isEnabled() && registered.unregister();
    }

    @Override
    public String prepare(
            final String text, @Nullable final OfflinePlayer player,
            @Nullable final Player other, final TagResolver.Builder tags
    ) {
        tags.tag("papi", (arguments, context) -> {
            final var placeholder = "%" + arguments.popOr("The name of a placeholder is missing").value() + "%";
            final var matcher = PLACEHOLDER.matcher(placeholder);
            final var value = matcher.matches() ? resolve(matcher, player, other) : Optional.<Component>empty();
            return Tag.selfClosingInserting(value.orElseGet(() -> Component.text(placeholder)));
        });
        if (text.indexOf('%') == -1) return text;
        final var count = new int[1];
        return TOKEN.matcher(text).replaceAll(token -> Matcher.quoteReplacement(token.group().startsWith("<")
                ? PLACEHOLDER.matcher(token.group()).replaceAll(
                        match -> Matcher.quoteReplacement(resolve(match, player, other)
                                .map(PlainTextComponentSerializer.plainText()::serialize)
                                .filter(value -> ARGUMENT.matcher(value).matches())
                                .orElseGet(match::group))
                )
                : resolve(token, player, other).map(value -> {
                    final var tag = "placeholderapi_" + count[0]++;
                    tags.tag(tag, Tag.selfClosingInserting(value));
                    return "<" + tag + ">";
                }).orElseGet(token::group)));
    }

    /**
     * Resolves a placeholder. The value of an own expansion keeps everything a string cannot hold.
     */
    private Optional<Component> resolve(
            final MatchResult match, @Nullable final OfflinePlayer player, @Nullable final Player other
    ) {
        final var online = player != null ? player.getPlayer() : null;
        final var relational = match.group(1).equalsIgnoreCase(RELATIONAL);
        if (relational && (online == null || other == null)) return Optional.empty();

        final var separator = relational ? match.group(2).indexOf('_') : -1;
        if (relational && separator == -1) return Optional.empty();
        final var name = relational ? match.group(2).substring(0, separator) : match.group(1);
        final var params = match.group(2).substring(separator + 1);

        final var own = expansions.get(name.toLowerCase(Locale.ROOT));
        if (own != null && own.isRegistered()) return (relational
                ? own.resolve(online, other, params)
                : own.resolve(player, params))
                .map(ComponentLike::asComponent);

        final var placeholder = match.group();
        final var value = relational
                ? PlaceholderAPI.setRelationalPlaceholders(online, other, placeholder)
                : PlaceholderAPI.setPlaceholders(player, placeholder);
        if (value.equals(placeholder)) return Optional.empty();
        return Optional.of(LEGACY.deserialize(
                value.replace(LegacyComponentSerializer.SECTION_CHAR, LegacyComponentSerializer.AMPERSAND_CHAR)
        ));
    }
}
