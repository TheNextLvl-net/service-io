package net.thenextlvl.service.plugin.placeholder.api;

import org.bukkit.OfflinePlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

public abstract class PlaceholderStore<T> implements Listener {
    // the most specific patterns come first, broad ones like balance_%s would otherwise
    // swallow params meant for balance_currency_%s_world_%s
    private static final Comparator<Pattern> SPECIFICITY = Comparator
            .<Pattern>comparingInt(pattern -> -literalLength(pattern))
            .thenComparingInt(PlaceholderStore::wildcards)
            .thenComparing(Pattern::pattern);

    private final Map<Pattern, PlaceholderResolver<T>> resolvers = new TreeMap<>(SPECIFICITY);
    private static final String WILDCARD = "([^{}]+)";

    private final Class<T> providerClass;
    private @Nullable T provider;

    protected final Plugin plugin;

    public PlaceholderStore(final Plugin plugin, final Class<T> providerClass) {
        this.plugin = plugin;
        this.providerClass = providerClass;
        updateServices();
        registerResolvers();
        plugin.getComponentLogger().info("Registered placeholders for {} ({})",
                providerClass.getSimpleName(), providerClass.getSimpleName());
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private void registerResolver(final Pattern pattern, final PlaceholderResolver<T> resolver) {
        resolvers.put(pattern, resolver);
    }

    protected final void registerResolver(final String regex, final PlaceholderResolver<T> resolver) {
        resolvers.put(Pattern.compile(regex.replace("%s", WILDCARD)), resolver);
    }

    protected abstract void registerResolvers();

    private static int wildcards(final Pattern pattern) {
        return pattern.pattern().split(Pattern.quote(WILDCARD), -1).length - 1;
    }

    private static int literalLength(final Pattern pattern) {
        return pattern.pattern().length() - wildcards(pattern) * WILDCARD.length();
    }

    public final @Nullable String resolve(final OfflinePlayer player, final String params) {
        try {
            if (provider != null) for (final var entry : resolvers.entrySet()) {
                final var matcher = entry.getKey().matcher(params);
                if (!matcher.matches()) continue;
                final var resolved = entry.getValue().resolve(provider, player, matcher);
                if (resolved != null) return resolved;
            }
            return null;
        } catch (final Exception e) {
            final var name = player.getName() != null ? player.getName() : player.getUniqueId().toString();
            plugin.getComponentLogger().warn("Failed to resolve placeholder '{}' for player {}", params, name, e);
            return null;
        }
    }

    public final boolean isEnabled() {
        return provider != null;
    }

    @EventHandler
    public void onServiceRegister(final ServiceRegisterEvent event) {
        if (providerClass.isInstance(event.getProvider().getProvider())) updateServices();
    }

    @EventHandler
    public void onServiceUnregister(final ServiceUnregisterEvent event) {
        if (providerClass.isInstance(event.getProvider().getProvider())) updateServices();
    }

    private void updateServices() {
        this.provider = plugin.getServer().getServicesManager().load(providerClass);
    }
}
