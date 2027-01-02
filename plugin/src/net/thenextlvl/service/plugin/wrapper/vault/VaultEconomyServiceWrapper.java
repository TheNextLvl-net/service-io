package net.thenextlvl.service.plugin.wrapper.vault;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import net.thenextlvl.service.Services;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.bank.feature.BankManagement;
import net.thenextlvl.service.economy.bank.feature.BankMembers;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.plugin.wrapper.Amounts;
import net.thenextlvl.service.plugin.wrapper.Blocking;
import net.thenextlvl.service.plugin.wrapper.Messages;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

import static net.milkbowl.vault.economy.EconomyResponse.ResponseType.FAILURE;
import static net.milkbowl.vault.economy.EconomyResponse.ResponseType.NOT_IMPLEMENTED;
import static net.milkbowl.vault.economy.EconomyResponse.ResponseType.SUCCESS;

@SuppressWarnings("deprecation")
public final class VaultEconomyServiceWrapper implements Economy, Wrapper {
    private final EconomyController economyController;
    private final Plugin plugin;

    public VaultEconomyServiceWrapper(final EconomyController economyController, final Plugin plugin) {
        this.economyController = economyController;
        this.plugin = plugin;
    }

    private Currency getCurrency() {
        return economyController.getDefaultCurrency();
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String getName() {
        if (economyController instanceof Wrapper) return economyController.getName();
        return economyController.getName() + " Wrapper";
    }

    @Override
    public boolean hasBankSupport() {
        return Services.find(BankController.class).isPresent();
    }

    @Override
    public int fractionalDigits() {
        return getCurrency().getFractionalDigits().orElse(-1);
    }

    @Override
    public String format(final double amount) {
        if (!Double.isFinite(amount)) return String.valueOf(amount);
        return PlainTextComponentSerializer.plainText()
                .serialize(getCurrency().format(BigDecimal.valueOf(amount), Locale.US));
    }

    @Override
    public String currencyNamePlural() {
        return getCurrency().getDisplayNamePlural(Locale.US)
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .orElse("");
    }

    @Override
    public String currencyNameSingular() {
        return getCurrency().getDisplayNameSingular(Locale.US)
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .orElse("");
    }

    @Override
    public boolean hasAccount(@Nullable final String name) {
        return hasAccount(name, null);
    }

    @Override
    public boolean hasAccount(@Nullable final OfflinePlayer player) {
        return hasAccount(player, null);
    }

    @Override
    public boolean hasAccount(@Nullable final String playerName, @Nullable final String worldName) {
        final var player = playerName != null ? plugin.getServer().getOfflinePlayerIfCached(playerName) : null;
        return hasAccount(player, worldName);
    }

    @Override
    public boolean hasAccount(@Nullable final OfflinePlayer player, @Nullable final String worldName) {
        return player != null && tryResolve(economyController.getAccount(player).exists(), false);
    }

    @Override
    public double getBalance(@Nullable final String name) {
        return getBalance(name, null);
    }

    @Override
    public double getBalance(@Nullable final OfflinePlayer player) {
        return getBalance(player, null);
    }

    @Override
    public double getBalance(@Nullable final String playerName, @Nullable final String worldName) {
        final var player = playerName != null ? plugin.getServer().getOfflinePlayerIfCached(playerName) : null;
        return getBalance(player, worldName);
    }

    @Override
    public double getBalance(@Nullable final OfflinePlayer player, @Nullable final String worldName) {
        if (player == null) return 0;
        return Blocking.balance(economyController.getAccount(player), getCurrency(), economyController.getName())
                .doubleValue();
    }

    @Override
    public boolean has(@Nullable final String name, final double amount) {
        return getBalance(name) >= amount;
    }

    @Override
    public boolean has(@Nullable final OfflinePlayer player, final double amount) {
        return getBalance(player) >= amount;
    }

    @Override
    public boolean has(@Nullable final String name, @Nullable final String worldName, final double amount) {
        return getBalance(name, worldName) >= amount;
    }

    @Override
    public boolean has(@Nullable final OfflinePlayer player, @Nullable final String worldName, final double amount) {
        return getBalance(player, worldName) >= amount;
    }

    @Override
    public EconomyResponse withdrawPlayer(@Nullable final String name, final double amount) {
        return withdrawPlayer(name, null, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(@Nullable final OfflinePlayer player, final double amount) {
        return withdrawPlayer(player, null, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(
            @Nullable final String playerName, @Nullable final String worldName, final double amount
    ) {
        final var player = playerName != null ? plugin.getServer().getOfflinePlayerIfCached(playerName) : null;
        return withdrawPlayer(player, worldName, amount);
    }

    @Override
    public EconomyResponse withdrawPlayer(
            @Nullable final OfflinePlayer player, @Nullable final String worldName, final double amount
    ) {
        if (player == null) return new EconomyResponse(amount, 0, FAILURE, "Player not found");
        return transact(economyController.getAccount(player), amount, Account::withdraw);
    }

    @Override
    public EconomyResponse depositPlayer(@Nullable final String name, final double amount) {
        return depositPlayer(name, null, amount);
    }

    @Override
    public EconomyResponse depositPlayer(@Nullable final OfflinePlayer player, final double amount) {
        return depositPlayer(player, null, amount);
    }

    @Override
    public EconomyResponse depositPlayer(
            @Nullable final String name, @Nullable final String worldName, final double amount
    ) {
        final var player = name != null ? plugin.getServer().getOfflinePlayerIfCached(name) : null;
        return depositPlayer(player, worldName, amount);
    }

    @Override
    public EconomyResponse depositPlayer(
            @Nullable final OfflinePlayer player, @Nullable final String worldName, final double amount
    ) {
        if (player == null) return new EconomyResponse(amount, 0, FAILURE, "Player not found");
        return transact(economyController.getAccount(player), amount, Account::deposit);
    }

    @Override
    public EconomyResponse createBank(final String name, @Nullable final String playerName) {
        final var player = playerName != null ? plugin.getServer().getOfflinePlayerIfCached(playerName) : null;
        return createBank(name, player);
    }

    @Override
    public EconomyResponse createBank(final String name, @Nullable final OfflinePlayer player) {
        return management(management -> {
            if (player == null) return new EconomyResponse(0, 0, FAILURE, "Player not found");
            resolve(management.createBank(name, player.getUniqueId()));
            return new EconomyResponse(0, 0, SUCCESS, null);
        });
    }

    @Override
    public EconomyResponse deleteBank(final String name) {
        return management(management -> withBank(name, bank -> resolve(management.deleteBank(bank.getId()))
                ? new EconomyResponse(0, 0, SUCCESS, null)
                : new EconomyResponse(0, 0, FAILURE, "Bank not found")));
    }

    @Override
    public EconomyResponse bankBalance(final String name) {
        return withBank(name, bank -> new EconomyResponse(0, balance(bank), SUCCESS, null));
    }

    @Override
    public EconomyResponse bankHas(final String name, final double amount) {
        return withBank(name, bank -> {
            final var balance = balance(bank);
            return new EconomyResponse(0, balance, balance >= amount ? SUCCESS : FAILURE, null);
        });
    }

    @Override
    public EconomyResponse bankWithdraw(final String name, final double amount) {
        return withBank(name, bank -> transact(bank, amount, Account::withdraw));
    }

    @Override
    public EconomyResponse bankDeposit(final String name, final double amount) {
        return withBank(name, bank -> transact(bank, amount, Account::deposit));
    }

    @Override
    public EconomyResponse isBankOwner(final String name, final String playerName) {
        final var player = plugin.getServer().getOfflinePlayerIfCached(playerName);
        return isBankOwner(name, player);
    }

    @Override
    public EconomyResponse isBankOwner(final String name, @Nullable final OfflinePlayer player) {
        return withBank(name, bank -> {
            final var owner = player != null && bank.getOwner().filter(player.getUniqueId()::equals).isPresent();
            return new EconomyResponse(0, balance(bank), owner ? SUCCESS : FAILURE, null);
        });
    }

    @Override
    public EconomyResponse isBankMember(final String name, @Nullable final String playerName) {
        final var player = playerName != null ? plugin.getServer().getOfflinePlayerIfCached(playerName) : null;
        return isBankMember(name, player);
    }

    @Override
    public EconomyResponse isBankMember(final String name, @Nullable final OfflinePlayer player) {
        return withBank(name, bank -> {
            final var member = player != null
                    && bank.getFeature(BankMembers.class)
                            .map(members -> resolve(members.getMembers()).contains(player.getUniqueId()))
                            .orElse(false);
            return new EconomyResponse(0, balance(bank), member ? SUCCESS : FAILURE, null);
        });
    }

    @Override
    public @Unmodifiable List<String> getBanks() {
        final var banks = Services.find(BankController.class).orElse(null);
        if (banks == null) return List.of();
        return tryResolve(banks.getBanks(), Set.of()).stream()
                .map(Bank::getName)
                .toList();
    }

    @Override
    public boolean createPlayerAccount(@Nullable final String playerName) {
        final var player = playerName != null ? plugin.getServer().getOfflinePlayerIfCached(playerName) : null;
        return player != null && createPlayerAccount(player);
    }

    @Override
    public boolean createPlayerAccount(@Nullable final OfflinePlayer player) {
        return createPlayerAccount(player, null);
    }

    @Override
    public boolean createPlayerAccount(@Nullable final String playerName, @Nullable final String worldName) {
        final var player = playerName != null ? plugin.getServer().getOfflinePlayerIfCached(playerName) : null;
        return player != null && createPlayerAccount(player, worldName);
    }

    @Override
    public boolean createPlayerAccount(@Nullable final OfflinePlayer player, @Nullable final String worldName) {
        if (player == null) return false;
        return economyController.getFeature(AccountCreation.class)
                .map(creation -> tryResolve(creation.createAccount(player), false))
                .orElse(false);
    }

    private EconomyResponse management(final Function<BankManagement, EconomyResponse> function) {
        return withBanks(banks -> banks.getFeature(BankManagement.class).map(function)
                .orElseGet(() -> new EconomyResponse(0, 0, NOT_IMPLEMENTED, "Banks cannot be created or deleted")));
    }

    /**
     * Vault identifies banks by their name, so a bank whose id is not the name is found among all banks. If several
     * banks have the name, none is used, because the money could go to the wrong one.
     */
    private EconomyResponse withBank(final String name, final Function<Bank, EconomyResponse> function) {
        return withBanks(banks -> {
            final var exact = resolve(banks.getBank(name))
                    .filter(bank -> bank.getName().equals(name) && bank.getId().equals(name));
            if (exact.isPresent()) return function.apply(exact.get());
            final var named = resolve(banks.getBanks()).stream().filter(bank -> bank.getName().equals(name)).toList();
            if (named.size() == 1) return function.apply(named.getFirst());
            return new EconomyResponse(0, 0, FAILURE, named.isEmpty()
                    ? "Bank not found"
                    : "There are " + named.size() + " banks with this name");
        });
    }

    private EconomyResponse withBanks(final Function<BankController, EconomyResponse> function) {
        final var banks = Services.find(BankController.class).orElse(null);
        if (banks == null) return new EconomyResponse(0, 0, NOT_IMPLEMENTED, "Bank support not available");
        try {
            return function.apply(banks);
        } catch (final RuntimeException e) {
            plugin.getComponentLogger().error("Bank request to {} failed, the Vault caller receives a failure response",
                    banks.getName(), e);
            return new EconomyResponse(0, 0, FAILURE, e.getMessage());
        }
    }

    private double balance(final Bank bank) {
        return resolve(bank.getBalance()).doubleValue();
    }

    private EconomyResponse transact(final Account account, final double amount, final Transaction transaction) {
        if (!Double.isFinite(amount)) return new EconomyResponse(amount, 0, FAILURE, "Invalid amount");
        final var currency = account.getCurrencyProvider().getDefaultCurrency();
        final var rounded = Amounts.round(BigDecimal.valueOf(amount), currency);
        final var result = Blocking.transact(
                transaction.apply(account, rounded, currency), economyController.getName()
        );
        if (result == null) return new EconomyResponse(amount, 0, FAILURE, "The economy did not answer");
        final var balance = result.balance()
                .orElseGet(() -> Blocking.balance(account, currency, economyController.getName()));
        return new EconomyResponse(rounded.doubleValue(), balance.doubleValue(),
                result.successful() ? SUCCESS : FAILURE, Messages.of(result));
    }

    private <T> T resolve(final Effect<T> effect) {
        return effect.await(Blocking.TIMEOUT);
    }

    @Contract("_, !null -> !null")
    private <T> @Nullable T tryResolve(final Effect<T> effect, @Nullable final T defaultValue) {
        return Blocking.await(effect, defaultValue, economyController.getName());
    }

    @FunctionalInterface
    private interface Transaction {
        Effect<TransactionResult> apply(Account account, BigDecimal amount, Currency currency);
    }
}
