package net.thenextlvl.service.providers.bankaccounts;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import pro.cloudnode.smp.bankaccounts.BankAccounts;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The only currency of BankAccounts, which has a symbol but no name.
 */
@NullMarked
record BankAccountsCurrency() implements Currency {
    /**
     * The highest amount the database of BankAccounts can store.
     */
    static final BigDecimal MAX_BALANCE = new BigDecimal("9999999999999.99");

    @Override
    public String getName() {
        return "money";
    }

    @Override
    public Component format(final BigDecimal amount, final Locale locale) {
        return MiniMessage.miniMessage().deserialize(BankAccounts.formatCurrency(amount));
    }

    @Override
    public Optional<Component> getSymbol() {
        return Optional.of(Component.text(BankAccounts.getCurrencySymbol()));
    }

    @Override
    public OptionalInt getFractionalDigits() {
        return OptionalInt.of(2);
    }

    @Override
    public Optional<BigDecimal> getMaxBalance() {
        return Optional.of(MAX_BALANCE);
    }
}
