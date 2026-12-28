package net.thenextlvl.service.placeholder;

import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;

/**
 * Connects a placeholder plugin.
 * <p>
 * Several placeholder plugins can be installed. Use {@link Placeholders} to replace the placeholders of all of them, and
 * {@link Expansion} to offer placeholders in all of them. A controller only works with its own plugin.
 *
 * @since 3.0.0
 */
public interface PlaceholderController extends Controller {
    /**
     * Offers the placeholders of an expansion in this plugin.
     * <p>
     * ServiceIO calls this for every expansion. Use {@link Expansion#register()} instead.
     *
     * @param expansion the expansion
     * @return {@code true} if the plugin accepted it
     * @since 3.0.0
     */
    boolean register(Expansion expansion);

    /**
     * Removes the placeholders of an expansion from this plugin.
     * <p>
     * ServiceIO calls this for every expansion. Use {@link Expansion#unregister()} instead.
     *
     * @param expansion the expansion
     * @return {@code true} if it was registered
     * @since 3.0.0
     */
    boolean unregister(Expansion expansion);

    /**
     * Prepares a MiniMessage text, so that the placeholders of this plugin are replaced when it is parsed.
     * <p>
     * Placeholders that are tags only have to be added to the tags. Placeholders in any other format are replaced with
     * tags in the returned text. Values must be inserted as components, so that tags in them are not parsed.
     * <p>
     * The added tags must be about the given players. The target of the parsed text can be someone else, for example the
     * viewer of a chat message.
     *
     * @param text   the text
     * @param player who the placeholders are about, or {@code null} if there is nobody
     * @param other  the other player for placeholders about two players, or {@code null} if there is none
     * @param tags   where to add tags
     * @return the text to parse
     * @since 3.0.0
     */
    String prepare(String text, @Nullable OfflinePlayer player, @Nullable Player other, TagResolver.Builder tags);
}
