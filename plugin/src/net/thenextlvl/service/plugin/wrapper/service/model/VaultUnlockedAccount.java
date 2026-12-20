package net.thenextlvl.service.plugin.wrapper.service.model;

import net.milkbowl.vault2.economy.Economy;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public final class VaultUnlockedAccount implements Account {
    private final @Nullable World world;
    private final Economy economy;
    private final UUID owner;
    private final String pluginName;

    public VaultUnlockedAccount(@Nullable final World world, final Economy economy, final UUID owner, final String pluginName) {
        this.world = world;
        this.economy = economy;
        this.owner = owner;
        this.pluginName = pluginName;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Optional<World> getWorld() {
        return Optional.ofNullable(world);
    }

    @Override
    public BigDecimal getBalance(final Currency currency) {
        if (!canHold(currency)) throw new IllegalArgumentException("Currency not supported: " + currency);
        final var worldName = worldName(currency);
        if (worldName == null) return economy.balance(pluginName, owner);
        return economy.balance(pluginName, owner, worldName, currency.getName());
    }

    @Override
    public TransactionResult deposit(final Number amount, final Currency currency) {
        return AccountLocks.withLock(economy, owner, currency, amount, () -> {
            if (!canHold(currency)) return TransactionResult.unsupported(currency);
            final var bdAmount = new BigDecimal(amount.toString());
            final var worldName = worldName(currency);
            final var response = worldName == null
                    ? economy.deposit(pluginName, owner, bdAmount)
                    : economy.deposit(pluginName, owner, worldName, currency.getName(), bdAmount);
            return new TransactionResult(currency, amount, response.balance, switch (response.type) {
                case SUCCESS -> TransactionResult.Status.SUCCESS;
                case FAILURE, NOT_IMPLEMENTED -> TransactionResult.Status.FAILURE;
            });
        });
    }

    @Override
    public TransactionResult withdraw(final Number amount, final Currency currency) {
        return AccountLocks.withLock(economy, owner, currency, amount, () -> {
            if (!canHold(currency)) return TransactionResult.unsupported(currency);
            final var bdAmount = new BigDecimal(amount.toString());
            final var worldName = worldName(currency);
            final var response = worldName == null
                    ? economy.withdraw(pluginName, owner, bdAmount)
                    : economy.withdraw(pluginName, owner, worldName, currency.getName(), bdAmount);
            return new TransactionResult(currency, amount, response.balance, switch (response.type) {
                case SUCCESS -> TransactionResult.Status.SUCCESS;
                case FAILURE -> response.amount.compareTo(response.balance) > 0
                        ? TransactionResult.Status.INSUFFICIENT_FUNDS
                        : TransactionResult.Status.FAILURE;
                case NOT_IMPLEMENTED -> TransactionResult.Status.FAILURE;
            });
        });
    }

    @Override
    public TransactionResult setBalance(final Number balance, final Currency currency) {
        return AccountLocks.withLock(economy, owner, currency, balance, () -> {
            if (!canHold(currency)) return TransactionResult.unsupported(currency);
            final var current = getBalance(currency);
            final var difference = new BigDecimal(balance.toString()).subtract(current);
            if (difference.compareTo(BigDecimal.ZERO) > 0) return deposit(difference, currency);
            else if (difference.compareTo(BigDecimal.ZERO) < 0) return withdraw(difference.negate(), currency);
            return new TransactionResult(currency, balance, current, TransactionResult.Status.SUCCESS);
        });
    }


    /**
     * VaultUnlocked cannot address a currency without a world.
     * The default currency of a global account uses the global overloads,
     * other currencies use the primary world, which VaultUnlocked treats as the default world.
     */
    private @Nullable String worldName(final Currency currency) {
        if (world != null) return world.getName();
        if (currency.getName().equals(economy.getDefaultCurrency(pluginName))) return null;
        return Bukkit.getWorlds().getFirst().getName();
    }

    @Override
    public boolean canHold(final Currency currency) {
        return currency instanceof VaultUnlockedCurrency(
                final Economy wrapped, final String currencyName, final String ignored
        ) && wrapped == economy && (world != null
                ? economy.accountSupportsCurrency(pluginName, owner, currencyName, world.getName())
                : economy.accountSupportsCurrency(pluginName, owner, currencyName));
    }
}
