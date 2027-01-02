package net.thenextlvl.service.providers.ezeconomy;

import com.skyblockexp.ezeconomy.core.EzEconomyPlugin;
import net.kyori.adventure.text.Component;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * A currency of the configuration of EzEconomy, which has no class for currencies.
 */
@NullMarked
record EzCurrency(EzEconomyPlugin plugin, String id) implements Currency {
    static Currency getDefault(final EzEconomyPlugin plugin) {
        return new EzCurrency(plugin, plugin.getDefaultCurrency());
    }

    /**
     * The ids are in lower case, because the commands of EzEconomy use them like this. Only the default currency is
     * used as it is written in the configuration.
     */
    static @Unmodifiable Set<Currency> getAll(final EzEconomyPlugin plugin) {
        final var defaultCurrency = getDefault(plugin);
        final var currencies = new LinkedHashSet<Currency>();
        currencies.add(defaultCurrency);
        final var configured = plugin.getConfig().getConfigurationSection("multi-currency.currencies");
        if (configured == null || !plugin.getConfig().getBoolean("multi-currency.enabled", false))
            return Set.copyOf(currencies);
        for (final var id : configured.getKeys(false))
            if (!id.equalsIgnoreCase(defaultCurrency.getName()))
                currencies.add(new EzCurrency(plugin, id.toLowerCase(Locale.ROOT)));
        return Set.copyOf(currencies);
    }

    @Override
    public String getName() {
        return id;
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return Component.text(plugin.getCurrencyFormatter().format(amount.doubleValue(), id));
    }

    @Override
    public Optional<Component> getSymbol() {
        return Optional.of(plugin.getCurrencyFormatter().getCurrencySymbol(id))
                .filter(symbol -> !symbol.isEmpty())
                .map(Component::text);
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return settings().map(settings -> settings.getString("display")).map(Component::text);
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return OptionalInt.of(Math.max(0, settings().map(settings -> settings.getInt("decimals", 2)).orElse(2)));
    }

    private Optional<ConfigurationSection> settings() {
        final var configured = plugin.getConfig().getConfigurationSection("multi-currency.currencies");
        if (configured == null) return Optional.empty();
        return configured.getKeys(false).stream()
                .filter(id::equalsIgnoreCase)
                .findFirst()
                .map(configured::getConfigurationSection);
    }
}
