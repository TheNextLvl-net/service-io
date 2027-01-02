package net.thenextlvl.service.providers.placeholderapi;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.clip.placeholderapi.expansion.Relational;
import net.kyori.adventure.text.ComponentLike;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.placeholder.Expansion;
import net.thenextlvl.service.placeholder.FormattedText;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * An expansion of ServiceIO in PlaceholderAPI.
 */
@NullMarked
final class RegisteredExpansion extends PlaceholderExpansion implements Relational {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.SECTION_CHAR)
            .hexColors()
            .useUnusualXRepeatedCharacterHexFormat()
            .build();

    private final Expansion expansion;

    RegisteredExpansion(final Expansion expansion) {
        this.expansion = expansion;
    }

    Expansion getExpansion() {
        return expansion;
    }

    Optional<ComponentLike> resolve(@Nullable final OfflinePlayer player, final String params) {
        final var parts = List.of(params.split(":", -1));
        return expansion.resolve(parts.getFirst().toLowerCase(Locale.ROOT), player, parts.subList(1, parts.size()));
    }

    Optional<ComponentLike> resolve(final Player player, final Player other, final String params) {
        final var parts = List.of(params.split(":", -1));
        return expansion.resolveRelational(
                parts.getFirst().toLowerCase(Locale.ROOT), player, other, parts.subList(1, parts.size())
        );
    }

    @Override
    public @Nullable String onRequest(@Nullable final OfflinePlayer player, final String params) {
        return resolve(player, params).map(RegisteredExpansion::toString).orElse(null);
    }

    @Override
    public @Nullable String onPlaceholderRequest(
            @Nullable final Player player, @Nullable final Player other, final String params
    ) {
        if (player == null || other == null) return null;
        return resolve(player, other, params).map(RegisteredExpansion::toString).orElse(null);
    }

    private static String toString(final ComponentLike value) {
        return value instanceof FormattedText(final var text) ? text : LEGACY.serialize(value.asComponent());
    }

    @Override
    public String getIdentifier() {
        return expansion.getName();
    }

    @Override
    public String getAuthor() {
        return String.join(", ", expansion.getPlugin().getPluginMeta().getAuthors());
    }

    @Override
    public String getVersion() {
        return expansion.getPlugin().getPluginMeta().getVersion();
    }

    @Override
    public @Unmodifiable List<String> getPlaceholders() {
        final var name = expansion.getName();
        return Stream.concat(
                Stream.concat(expansion.getGlobalPlaceholders().stream(), expansion.getPlayerPlaceholders().stream())
                        .map(placeholder -> "%" + name + "_" + placeholder + "%"),
                expansion.getRelationalPlaceholders().stream()
                        .map(placeholder -> "%rel_" + name + "_" + placeholder + "%")
        ).sorted().toList();
    }

    @Override
    public boolean persist() {
        return true;
    }
}
