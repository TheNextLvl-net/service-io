package net.thenextlvl.service.providers.essentials;

import com.earth2me.essentials.api.Economy;
import net.ess3.api.IEssentials;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;

/**
 * The only currency of Essentials. It has no name in Essentials and stores any number of fraction digits.
 */
@NullMarked
record EssentialsCurrency(IEssentials essentials) implements Currency {
    @Override
    public String getName() {
        return "money";
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return MiniMessage.miniMessage().deserialize(Economy.format(amount));
    }

    @Override
    public Optional<Component> getSymbol() {
        return Optional.ofNullable(essentials.getSettings().getCurrencySymbol())
                .filter(symbol -> !symbol.isEmpty())
                .map(Component::text);
    }

    @Override
    public Optional<BigDecimal> getStartBalance() {
        return Optional.ofNullable(essentials.getSettings().getStartingBalance());
    }

    @Override
    public Optional<BigDecimal> getMinBalance() {
        return Optional.ofNullable(essentials.getSettings().getMinMoney());
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return Optional.ofNullable(essentials.getSettings().getMaxMoney());
    }
}
