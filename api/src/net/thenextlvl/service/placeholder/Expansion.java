package net.thenextlvl.service.placeholder;

import com.google.common.base.Preconditions;
import net.kyori.adventure.text.ComponentLike;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * The placeholders a plugin offers. They are defined once and work in every placeholder plugin that is installed.
 * <pre>{@code
 * Expansion.builder(plugin, "duels")
 *         .global("arenas", arguments -> Component.text(arenas.size()))
 *         .player("wins", (player, arguments) -> Component.text(getWins(player)))
 *         .relational("rival", (player, other, arguments) -> Component.text(isRival(player, other) ? "⚔" : ""))
 *         .build().register();
 * }</pre>
 * In PlaceholderAPI, these are {@code %duels_arenas%}, {@code %duels_wins%} and {@code %rel_duels_rival%}, and in
 * MiniPlaceholders {@code <duels_arenas>}, {@code <duels_wins>} and {@code <duels_rel_rival>}. Arguments follow the name in
 * both, separated by colons: {@code %duels_wins:ranked%} and {@code <duels_wins:ranked>}. In PlaceholderAPI, an argument
 * cannot contain a colon.
 * <p>
 * Placeholders can be asked for on any thread and have to answer immediately. A placeholder that returns {@code null}
 * or throws an exception stays in the text as it is.
 *
 * @see Placeholders
 * @since 3.0.0
 */
public final class Expansion {
    private static final Pattern NAME = Pattern.compile("[a-z0-9-]+");
    private static final Pattern PLACEHOLDER = Pattern.compile("[a-z0-9_-]+");

    private final Plugin plugin;
    private final String name;
    private final Map<String, GlobalPlaceholder> global;
    private final Map<String, PlayerPlaceholder> player;
    private final Map<String, RelationalPlaceholder> relational;

    private Expansion(final Builder builder) {
        this.plugin = builder.plugin;
        this.name = builder.name;
        this.global = Map.copyOf(builder.global);
        this.player = Map.copyOf(builder.player);
        this.relational = Map.copyOf(builder.relational);
    }

    /**
     * Starts an expansion.
     *
     * @param plugin the plugin that offers the placeholders
     * @param name   what the placeholders start with. It consists of lowercase letters, digits and hyphens
     * @return the builder
     * @throws IllegalArgumentException if the name contains anything else
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static Builder builder(final Plugin plugin, final String name) {
        return new Builder(plugin, name);
    }

    /**
     * Returns the plugin that offers the placeholders.
     *
     * @return the plugin
     * @since 3.0.0
     */
    @Contract(pure = true)
    public Plugin getPlugin() {
        return plugin;
    }

    /**
     * Returns what the placeholders start with.
     *
     * @return the name
     * @since 3.0.0
     */
    @Contract(pure = true)
    public String getName() {
        return name;
    }

    /**
     * Returns the names of the placeholders that need no player.
     *
     * @return the names, without the name of the expansion
     * @since 3.0.0
     */
    @Contract(pure = true)
    public @Unmodifiable Set<String> getGlobalPlaceholders() {
        return global.keySet();
    }

    /**
     * Returns the names of the placeholders about a player.
     *
     * @return the names, without the name of the expansion
     * @since 3.0.0
     */
    @Contract(pure = true)
    public @Unmodifiable Set<String> getPlayerPlaceholders() {
        return player.keySet();
    }

    /**
     * Returns the names of the placeholders about two players.
     *
     * @return the names, without the name of the expansion
     * @since 3.0.0
     */
    @Contract(pure = true)
    public @Unmodifiable Set<String> getRelationalPlaceholders() {
        return relational.keySet();
    }

    /**
     * Resolves a placeholder that needs no player or one that is about a player.
     *
     * @param placeholder the name of the placeholder, without the name of the expansion
     * @param player      the player, or {@code null} if there is none
     * @param arguments   the arguments
     * @return the value, or empty if there is no such placeholder or it has no value
     * @since 3.0.0
     */
    public Optional<ComponentLike> resolve(
            final String placeholder, @Nullable final OfflinePlayer player, final List<String> arguments
    ) {
        final var global = this.global.get(placeholder);
        if (global != null) return resolve(placeholder, () -> global.resolve(arguments));
        final var resolver = this.player.get(placeholder);
        if (resolver == null || player == null) return Optional.empty();
        return resolve(placeholder, () -> resolver.resolve(player, arguments));
    }

    /**
     * Resolves a placeholder about two players.
     *
     * @param placeholder the name of the placeholder, without the name of the expansion
     * @param player      the player
     * @param other       the other player
     * @param arguments   the arguments
     * @return the value, or empty if there is no such placeholder or it has no value
     * @since 3.0.0
     */
    public Optional<ComponentLike> resolveRelational(
            final String placeholder, final Player player, final Player other, final List<String> arguments
    ) {
        final var resolver = relational.get(placeholder);
        if (resolver == null) return Optional.empty();
        return resolve(placeholder, () -> resolver.resolve(player, other, arguments));
    }

    private Optional<ComponentLike> resolve(
            final String placeholder, final Supplier<? extends @Nullable ComponentLike> resolver
    ) {
        try {
            return Optional.ofNullable(resolver.get());
        } catch (final RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to resolve the placeholder " + name + "_" + placeholder, e);
            return Optional.empty();
        }
    }

    /**
     * Offers the placeholders in every placeholder plugin, including those that are enabled later. They are removed when
     * the plugin is disabled.
     *
     * @return this expansion
     * @since 3.0.0
     */
    @Contract("-> this")
    public Expansion register() {
        plugin.getServer().getServicesManager().register(Expansion.class, this, plugin, ServicePriority.Normal);
        return this;
    }

    /**
     * Removes the placeholders from every placeholder plugin.
     *
     * @since 3.0.0
     */
    public void unregister() {
        plugin.getServer().getServicesManager().unregister(Expansion.class, this);
    }

    @Override
    public String toString() {
        return "Expansion{name=" + name + ", plugin=" + plugin.getName() + '}';
    }

    /**
     * Collects the placeholders of an expansion.
     * <p>
     * The name of a placeholder consists of lowercase letters, digits, hyphens and underscores. Only a relational
     * placeholder can have the same name as another one.
     *
     * @since 3.0.0
     */
    public static final class Builder {
        private final Map<String, GlobalPlaceholder> global = new LinkedHashMap<>();
        private final Map<String, PlayerPlaceholder> player = new LinkedHashMap<>();
        private final Map<String, RelationalPlaceholder> relational = new LinkedHashMap<>();
        private final Plugin plugin;
        private final String name;

        private Builder(final Plugin plugin, final String name) {
            Preconditions.checkArgument(NAME.matcher(name).matches(), "Invalid name of an expansion: %s", name);
            this.plugin = plugin;
            this.name = name;
        }

        /**
         * Adds a placeholder that needs no player.
         *
         * @param name        the name
         * @param placeholder returns the value
         * @return this builder
         * @throws IllegalArgumentException if the name is invalid or taken
         * @since 3.0.0
         */
        @Contract(value = "_, _ -> this", mutates = "this")
        public Builder global(final String name, final GlobalPlaceholder placeholder) {
            check(name, !global.containsKey(name) && !player.containsKey(name));
            global.put(name, placeholder);
            return this;
        }

        /**
         * Adds a placeholder about a player, who can be offline.
         *
         * @param name        the name
         * @param placeholder returns the value
         * @return this builder
         * @throws IllegalArgumentException if the name is invalid or taken
         * @since 3.0.0
         */
        @Contract(value = "_, _ -> this", mutates = "this")
        public Builder player(final String name, final PlayerPlaceholder placeholder) {
            check(name, !global.containsKey(name) && !player.containsKey(name));
            player.put(name, placeholder);
            return this;
        }

        /**
         * Adds a placeholder about two players, for example whether they are friends.
         *
         * @param name        the name
         * @param placeholder returns the value
         * @return this builder
         * @throws IllegalArgumentException if the name is invalid or taken
         * @since 3.0.0
         */
        @Contract(value = "_, _ -> this", mutates = "this")
        public Builder relational(final String name, final RelationalPlaceholder placeholder) {
            check(name, !relational.containsKey(name));
            relational.put(name, placeholder);
            return this;
        }

        private static void check(final String name, final boolean available) {
            Preconditions.checkArgument(PLACEHOLDER.matcher(name).matches(), "Invalid name of a placeholder: %s", name);
            Preconditions.checkArgument(available, "There already is a placeholder named %s", name);
        }

        /**
         * Creates the expansion.
         *
         * @return the expansion
         * @since 3.0.0
         */
        @Contract(value = "-> new", pure = true)
        public Expansion build() {
            return new Expansion(this);
        }
    }

    /**
     * Returns the value of a placeholder that needs no player.
     *
     * @since 3.0.0
     */
    @FunctionalInterface
    public interface GlobalPlaceholder {
        /**
         * Returns the value.
         *
         * @param arguments the arguments
         * @return a component, {@link FormattedText}, or {@code null} to keep the placeholder in the text
         * @since 3.0.0
         */
        @Nullable
        ComponentLike resolve(@Unmodifiable List<String> arguments);
    }

    /**
     * Returns the value of a placeholder about a player.
     *
     * @since 3.0.0
     */
    @FunctionalInterface
    public interface PlayerPlaceholder {
        /**
         * Returns the value.
         *
         * @param player    the player, who can be offline
         * @param arguments the arguments
         * @return a component, {@link FormattedText}, or {@code null} to keep the placeholder in the text
         * @since 3.0.0
         */
        @Nullable
        ComponentLike resolve(OfflinePlayer player, @Unmodifiable List<String> arguments);
    }

    /**
     * Returns the value of a placeholder about two players.
     *
     * @since 3.0.0
     */
    @FunctionalInterface
    public interface RelationalPlaceholder {
        /**
         * Returns the value.
         *
         * @param player    the player
         * @param other     the other player
         * @param arguments the arguments
         * @return a component, {@link FormattedText}, or {@code null} to keep the placeholder in the text
         * @since 3.0.0
         */
        @Nullable
        ComponentLike resolve(Player player, Player other, @Unmodifiable List<String> arguments);
    }
}
