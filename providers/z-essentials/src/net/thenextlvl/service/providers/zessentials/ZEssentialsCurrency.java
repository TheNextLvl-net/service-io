package net.thenextlvl.service.providers.zessentials;

import fr.maxlego08.essentials.api.economy.Economy;
import fr.maxlego08.essentials.api.utils.component.AdventureComponent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Holds the name instead of the native economy, which is replaced when the plugin reloads.
 */
@NullMarked
record ZEssentialsCurrency(ZEssentialsEconomyController controller, String name) implements Currency {
    @Override
    public String getName() {
        return name;
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return find().map(economy -> component(controller.manager().format(economy, amount)))
                .orElseGet(() -> Component.text(amount.toPlainString() + " " + name));
    }

    @Override
    public Optional<Component> getSymbol() {
        return find().map(Economy::getSymbol).filter(symbol -> !symbol.isEmpty()).map(this::component);
    }

    @Override
    public Optional<Component> getDisplayNameSingular(final Locale locale) {
        return find().map(Economy::getDisplayName).map(this::component);
    }

    @Override
    public Optional<Component> getDisplayNamePlural(final Locale locale) {
        return getDisplayNameSingular(locale);
    }

    /**
     * The columns of the database have two decimal places, more would be lost when the balance is saved.
     */
    @Override
    public OptionalInt getFractionalDigits() {
        return OptionalInt.of(2);
    }

    @Override
    public Optional<BigDecimal> getMinBalance() {
        return find().map(Economy::getMinValue);
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return find().map(Economy::getMaxValue);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return find().filter(type::isInstance).map(type::cast);
    }

    Economy require() {
        return find().orElseThrow(() -> new IllegalStateException("The economy " + name + " does not exist anymore"));
    }

    private Optional<Economy> find() {
        return controller.manager().getEconomy(name);
    }

    private Component component(final String text) {
        if (controller.essentials().getComponentMessage() instanceof final AdventureComponent adventure)
            return adventure.getComponent(text);
        return LegacyComponentSerializer.legacyAmpersand().deserialize(text);
    }
}
