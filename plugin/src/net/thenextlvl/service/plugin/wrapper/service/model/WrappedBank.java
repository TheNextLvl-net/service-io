package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankAction;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import org.bukkit.Server;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

public final class WrappedBank extends WrappedBalance implements Bank {
    private final @Nullable UUID owner;
    private final Server server;
    private final String name;

    public WrappedBank(
            final CurrencyProvider provider, final Economy economy, final Server server,
            final String name, @Nullable final UUID owner
    ) {
        super(provider, economy);
        this.owner = owner;
        this.server = server;
        this.name = name;
    }

    @Override
    public String getId() {
        return name;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Optional<UUID> getOwner() {
        return Optional.ofNullable(owner);
    }

    @Override
    public Effect<Boolean> isAllowed(final UUID player, final BankAction action) {
        return Effect.of(() -> {
            final var offline = server.getOfflinePlayer(player);
            return economy.isBankOwner(name, offline).transactionSuccess()
                    || economy.isBankMember(name, offline).transactionSuccess();
        });
    }

    @Override
    protected Object lock() {
        return name;
    }

    @Override
    protected boolean find() {
        return exists(economy, name);
    }

    /**
     * Vault cannot tell whether a bank exists. Some economies answer with a balance of zero for every name, but refuse
     * to compare the balance of a bank that does not exist.
     */
    public static boolean exists(final Economy economy, final String name) {
        final var response = economy.bankBalance(name);
        return response.transactionSuccess()
                && (response.balance != 0
                        || economy.bankHas(name, 0).type != EconomyResponse.ResponseType.FAILURE);
    }

    @Override
    protected double balance() {
        return economy.bankBalance(name).balance;
    }

    @Override
    protected EconomyResponse requestDeposit(final double amount) {
        return economy.bankDeposit(name, amount);
    }

    @Override
    protected EconomyResponse requestWithdrawal(final double amount) {
        return economy.bankWithdraw(name, amount);
    }
}
