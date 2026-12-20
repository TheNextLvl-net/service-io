package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.chat.ChatController;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

final class ChatConverter extends PlayerConverter<ChatController> {
    public ChatConverter(final Plugin plugin, final ChatController source, final ChatController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert(final OfflinePlayer player) {
        return source.resolveProfile(player).flatMap(profile -> target.resolveProfile(player)
                .map(targetProfile -> {
                    final var who = " of player " + describe(player) + " was not set";
                    profile.getPrefixes().forEach((priority, prefix) -> report.expect(
                            targetProfile.setPrefix(prefix, priority), "Prefix '" + prefix + "' (priority " + priority + ")" + who));
                    profile.getSuffixes().forEach((priority, suffix) -> report.expect(
                            targetProfile.setSuffix(suffix, priority), "Suffix '" + suffix + "' (priority " + priority + ")" + who));
                    profile.getDisplayName().ifPresent(name -> report.expect(
                            targetProfile.setDisplayName(name), "Display name '" + name + "'" + who));
                    return null;
                }));
    }
}
