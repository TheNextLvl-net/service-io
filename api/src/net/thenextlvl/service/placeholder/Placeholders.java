package net.thenextlvl.service.placeholder;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.jspecify.annotations.Nullable;

/**
 * Replaces the placeholders of all installed placeholder plugins at once.
 * <pre>{@code
 * player.sendMessage(Placeholders.parse("<green>Hello %player_name%, you have <serviceio_balance_formatted>", player));
 * }</pre>
 * The text is written in MiniMessage. Without a placeholder plugin, only its other tags are applied. A placeholder nobody
 * knows stays in the text as it is.
 * <p>
 * Tags in the values of placeholders are not parsed, since a player might have chosen the value.
 *
 * @see Expansion
 * @since 3.0.0
 */
public final class Placeholders {
    private Placeholders() {
    }

    /**
     * Parses a text and replaces its placeholders.
     *
     * @param text   the text
     * @param player who the placeholders are about, or {@code null} to only replace placeholders that need no player
     * @param tags   other tags to replace, which take precedence over placeholders
     * @return the component
     * @since 3.0.0
     */
    public static Component parse(final String text, @Nullable final OfflinePlayer player, final TagResolver... tags) {
        return parse(text, player, null, tags);
    }

    /**
     * Parses a text and replaces its placeholders, including those about two players.
     *
     * @param text   the text
     * @param player who the placeholders are about
     * @param other  the other player for placeholders about two players
     * @param tags   other tags to replace, which take precedence over placeholders
     * @return the component
     * @since 3.0.0
     */
    public static Component parseRelational(final String text, final Player player, final Player other, final TagResolver... tags) {
        return parse(text, player, other, tags);
    }

    private static Component parse(final String text, @Nullable final OfflinePlayer player, @Nullable final Player other, final TagResolver... tags) {
        final var placeholders = TagResolver.builder();
        var prepared = text;
        for (final var controller : Bukkit.getServicesManager().getRegistrations(PlaceholderController.class).stream()
                .map(RegisteredServiceProvider::getProvider).toList())
            prepared = controller.prepare(prepared, player, other, placeholders);
        final var resolver = placeholders.resolvers(tags).build();
        final var online = player != null ? player.getPlayer() : null;
        return online != null
                ? MiniMessage.miniMessage().deserialize(prepared, online, resolver)
                : MiniMessage.miniMessage().deserialize(prepared, resolver);
    }
}
