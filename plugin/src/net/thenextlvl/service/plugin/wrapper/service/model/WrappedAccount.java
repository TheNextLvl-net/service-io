package net.thenextlvl.service.plugin.wrapper.service.model;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import org.bukkit.OfflinePlayer;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public final class WrappedAccount extends WrappedBalance implements PlayerAccount {
    private final OfflinePlayer holder;

    public WrappedAccount(final CurrencyProvider provider, final Economy economy, final OfflinePlayer holder) {
        super(provider, economy);
        this.holder = holder;
    }

    @Override
    public UUID getOwner() {
        return holder.getUniqueId();
    }

    /**
     * Answers for online players only: Vault does not tell whether an economy has a balance in memory, but plugins read
     * the balance of online players on the server thread all the time.
     */
    @Override
    public Optional<BigDecimal> getCachedBalance(final Currency currency) {
        return canHold(currency) && holder.isOnline() ? Optional.of(read(currency)) : Optional.empty();
    }

    @Override
    protected Object lock() {
        return holder.getUniqueId();
    }

    @Override
    protected boolean find() {
        return economy.hasAccount(Accounts.named(holder));
    }

    @Override
    protected double balance() {
        return economy.getBalance(Accounts.named(holder));
    }

    @Override
    protected EconomyResponse requestDeposit(final double amount) {
        return economy.depositPlayer(Accounts.named(holder), amount);
    }

    @Override
    protected EconomyResponse requestWithdrawal(final double amount) {
        return economy.withdrawPlayer(Accounts.named(holder), amount);
    }
}
