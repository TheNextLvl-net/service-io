package net.thenextlvl.service.plugin.placeholder.permission;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.plugin.placeholder.api.LastKnown;
import net.thenextlvl.service.plugin.placeholder.api.PlaceholderStore;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Placeholders for the prefix, suffix and groups of a player. Those of a player who has to be loaded are the last known
 * ones.
 */
public final class ServicePermissionPlaceholderStore extends PlaceholderStore<PermissionController> {
    private static final Duration INTERVAL = Duration.ofSeconds(1);

    private final LastKnown<Key, Optional<String>> prefixes = new LastKnown<>(INTERVAL);
    private final LastKnown<Key, Optional<String>> suffixes = new LastKnown<>(INTERVAL);
    private final LastKnown<Key, Optional<String>> primaryGroups = new LastKnown<>(INTERVAL);
    private final LastKnown<Key, Set<String>> groups = new LastKnown<>(INTERVAL);

    public ServicePermissionPlaceholderStore(final Plugin plugin) {
        super(plugin, PermissionController.class);
    }

    @Override
    protected void registerResolvers() {
        // %serviceio_prefix%
        registerResolver("prefix", (provider, player, matcher) -> provider.getUser(player).getFeature(Prefixes.class)
                .flatMap(user -> user.getCachedPrefix()
                        .or(() -> prefixes.get(key(provider, player), user.getPrefix()).flatMap(prefix -> prefix)))
                .orElse(""));

        // %serviceio_suffix%
        registerResolver("suffix", (provider, player, matcher) -> provider.getUser(player).getFeature(Prefixes.class)
                .flatMap(user -> user.getCachedSuffix()
                        .or(() -> suffixes.get(key(provider, player), user.getSuffix()).flatMap(suffix -> suffix)))
                .orElse(""));

        // %serviceio_displayname%
        registerResolver("displayname", (provider, player, matcher) -> Optional.ofNullable(player.getPlayer())
                .map(online -> PlainTextComponentSerializer.plainText().serialize(online.displayName()))
                .orElseGet(player::getName));

        // %serviceio_group%
        registerResolver("group", (provider, player, matcher) -> provider.getUser(player).getFeature(GroupMember.class)
                .flatMap(member -> primaryGroups.get(key(provider, player), member.getPrimaryGroup()))
                .flatMap(group -> group)
                .orElse(""));

        // %serviceio_groups%
        registerResolver("groups", (provider, player, matcher) -> provider.getUser(player).getFeature(GroupMember.class)
                .flatMap(member -> groups.get(key(provider, player), member.getGroups()))
                .orElseGet(Set::of).stream()
                .sorted()
                .collect(Collectors.joining(", ")));
    }

    private static Key key(final PermissionController provider, final OfflinePlayer player) {
        return new Key(provider, player.getUniqueId());
    }

    private record Key(PermissionController provider, UUID player) {
    }
}
