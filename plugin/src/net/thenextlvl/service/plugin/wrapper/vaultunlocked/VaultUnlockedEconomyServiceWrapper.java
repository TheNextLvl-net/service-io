package net.thenextlvl.service.plugin.wrapper.vaultunlocked;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.milkbowl.vault2.economy.AccountPermission;
import net.milkbowl.vault2.economy.Economy;
import net.milkbowl.vault2.economy.EconomyResponse;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.AccountDeletion;
import net.thenextlvl.service.plugin.wrapper.Amounts;
import net.thenextlvl.service.plugin.wrapper.Blocking;
import net.thenextlvl.service.plugin.wrapper.Messages;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static net.milkbowl.vault2.economy.EconomyResponse.ResponseType.FAILURE;
import static net.milkbowl.vault2.economy.EconomyResponse.ResponseType.SUCCESS;

@SuppressWarnings("deprecation")
public final class VaultUnlockedEconomyServiceWrapper implements Economy, Wrapper {
    private final EconomyController economyController;
    private final @Nullable AccountCreation creation;
    private final Plugin plugin;

    public VaultUnlockedEconomyServiceWrapper(final EconomyController economyController, final Plugin plugin) {
        this(economyController, null, plugin);
    }

    /**
     * Creates a wrapper for an economy whose plugin has more than one API.
     *
     * @param economyController the economy
     * @param creation          creates accounts if the economy itself cannot
     * @param plugin            the plugin of the economy
     */
    public VaultUnlockedEconomyServiceWrapper(final EconomyController economyController, @Nullable final AccountCreation creation, final Plugin plugin) {
        this.economyController = economyController;
        this.creation = economyController.getFeature(AccountCreation.class).orElse(creation);
        this.plugin = plugin;
    }

    private Currency getCurrency() {
        return economyController.getDefaultCurrency();
    }

    private Optional<Currency> getCurrency(final String name) {
        return economyController.getCurrency(name);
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
    public boolean hasSharedAccountSupport() {
        return false;
    }

    @Override
    public boolean hasMultiCurrencySupport() {
        return economyController.getCurrencies().size() > 1;
    }

    @Override
    public int fractionalDigits(final String pluginName) {
        return getCurrency().getFractionalDigits().orElse(-1);
    }

    @Override
    public String format(final BigDecimal amount) {
        return PlainTextComponentSerializer.plainText().serialize(getCurrency().format(amount, Locale.US));
    }

    @Override
    public String format(final String pluginName, final BigDecimal amount) {
        return format(amount);
    }

    @Override
    public String format(final BigDecimal amount, final String currency) {
        return getCurrency(currency)
                .map(c -> PlainTextComponentSerializer.plainText().serialize(c.format(amount, Locale.US)))
                .orElseGet(() -> format(amount));
    }

    @Override
    public String format(final String pluginName, final BigDecimal amount, final String currency) {
        return format(amount, currency);
    }

    @Override
    public boolean hasCurrency(final String currency) {
        return getCurrency(currency).isPresent();
    }

    @Override
    public String getDefaultCurrency(final String pluginName) {
        return getCurrency().getName();
    }

    @Override
    public String defaultCurrencyNamePlural(final String pluginName) {
        return getCurrency().getDisplayNamePlural(Locale.US)
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .orElse("");
    }

    @Override
    public String defaultCurrencyNameSingular(final String pluginName) {
        return getCurrency().getDisplayNameSingular(Locale.US)
                .map(PlainTextComponentSerializer.plainText()::serialize)
                .orElse("");
    }

    @Override
    public Collection<String> currencies() {
        return economyController.getCurrencies().stream()
                .map(Currency::getName)
                .toList();
    }

    @Override
    public boolean createAccount(final UUID accountID, final String name) {
        return creation != null && tryResolve(creation.createAccount(accountID), false);
    }

    @Override
    public boolean createAccount(final UUID accountID, final String name, final boolean player) {
        return createAccount(accountID, name);
    }

    @Override
    public boolean createAccount(final UUID accountID, final String name, final String worldName) {
        return createAccount(accountID, name);
    }

    @Override
    public boolean createAccount(final UUID accountID, final String name, final String worldName, final boolean player) {
        return createAccount(accountID, name);
    }

    @Override
    public Map<UUID, String> getUUIDNameMap() {
        return tryResolve(economyController.getAccounts(), Set.<PlayerAccount>of()).stream()
                .map(PlayerAccount::getOwner)
                .distinct()
                .collect(Collectors.toUnmodifiableMap(Function.identity(), uuid -> Objects.requireNonNullElse(
                        plugin.getServer().getOfflinePlayer(uuid).getName(), uuid.toString())));
    }

    @Override
    public Optional<String> getAccountName(final UUID accountID) {
        if (!hasAccount(accountID)) return Optional.empty();
        return Optional.ofNullable(plugin.getServer().getOfflinePlayer(accountID).getName());
    }

    @Override
    public boolean hasAccount(final UUID accountID) {
        return tryResolve(economyController.getAccount(accountID).exists(), false);
    }

    @Override
    public boolean hasAccount(final UUID accountID, final String worldName) {
        return hasAccount(accountID);
    }

    @Override
    public boolean renameAccount(final UUID accountID, final String name) {
        return false;
    }

    @Override
    public boolean renameAccount(final String plugin, final UUID accountID, final String name) {
        return false;
    }

    @Override
    public boolean deleteAccount(final String plugin, final UUID accountID) {
        return economyController.getFeature(AccountDeletion.class)
                .map(deletion -> tryResolve(deletion.deleteAccount(accountID), false))
                .orElse(false);
    }

    @Override
    public boolean accountSupportsCurrency(final String plugin, final UUID accountID, final String currency) {
        return getCurrency(currency).map(economyController.getAccount(accountID)::canHold).orElse(false)
                && hasAccount(accountID);
    }

    @Override
    public boolean accountSupportsCurrency(final String plugin, final UUID accountID, final String currency, final String world) {
        return accountSupportsCurrency(plugin, accountID, currency);
    }

    @Override
    public BigDecimal getBalance(final String pluginName, final UUID accountID) {
        return getBalance(accountID, getCurrency());
    }

    @Override
    public BigDecimal getBalance(final String pluginName, final UUID accountID, final String world) {
        return getBalance(pluginName, accountID);
    }

    @Override
    public BigDecimal getBalance(final String pluginName, final UUID accountID, final String world, final String currency) {
        return getBalance(accountID, getCurrency(currency).orElseGet(this::getCurrency));
    }

    private BigDecimal getBalance(final UUID accountID, final Currency currency) {
        return Blocking.balance(economyController.getAccount(accountID), currency, economyController.getName());
    }

    @Override
    public boolean has(final String pluginName, final UUID accountID, final BigDecimal amount) {
        return getBalance(pluginName, accountID).compareTo(amount) >= 0;
    }

    @Override
    public boolean has(final String pluginName, final UUID accountID, final String worldName, final BigDecimal amount) {
        return has(pluginName, accountID, amount);
    }

    @Override
    public boolean has(final String pluginName, final UUID accountID, final String worldName, final String currency, final BigDecimal amount) {
        return getBalance(pluginName, accountID, worldName, currency).compareTo(amount) >= 0;
    }

    @Override
    public EconomyResponse withdraw(final String pluginName, final UUID accountID, final BigDecimal amount) {
        return transact(accountID, amount, getCurrency(), Account::withdraw);
    }

    @Override
    public EconomyResponse withdraw(final String pluginName, final UUID accountID, final String worldName, final BigDecimal amount) {
        return withdraw(pluginName, accountID, amount);
    }

    @Override
    public EconomyResponse withdraw(final String pluginName, final UUID accountID, final String worldName, final String currency, final BigDecimal amount) {
        return getCurrency(currency)
                .map(found -> transact(accountID, amount, found, Account::withdraw))
                .orElseGet(() -> new EconomyResponse(amount, BigDecimal.ZERO, FAILURE, "Currency not found"));
    }

    @Override
    public EconomyResponse deposit(final String pluginName, final UUID accountID, final BigDecimal amount) {
        return transact(accountID, amount, getCurrency(), Account::deposit);
    }

    @Override
    public EconomyResponse deposit(final String pluginName, final UUID accountID, final String worldName, final BigDecimal amount) {
        return deposit(pluginName, accountID, amount);
    }

    @Override
    public EconomyResponse deposit(final String pluginName, final UUID accountID, final String worldName, final String currency, final BigDecimal amount) {
        return getCurrency(currency)
                .map(found -> transact(accountID, amount, found, Account::deposit))
                .orElseGet(() -> new EconomyResponse(amount, BigDecimal.ZERO, FAILURE, "Currency not found"));
    }

    @Override
    public boolean createSharedAccount(final String pluginName, final UUID accountID, final String name, final UUID owner) {
        return false;
    }

    @Override
    public boolean isAccountOwner(final String pluginName, final UUID accountID, final UUID uuid) {
        return accountID.equals(uuid);
    }

    @Override
    public boolean setOwner(final String pluginName, final UUID accountID, final UUID uuid) {
        return false;
    }

    @Override
    public boolean isAccountMember(final String pluginName, final UUID accountID, final UUID uuid) {
        return isAccountOwner(pluginName, accountID, uuid);
    }

    @Override
    public boolean addAccountMember(final String pluginName, final UUID accountID, final UUID uuid) {
        return false;
    }

    @Override
    public boolean addAccountMember(final String pluginName, final UUID accountID, final UUID uuid, final AccountPermission... initialPermissions) {
        return false;
    }

    @Override
    public boolean removeAccountMember(final String pluginName, final UUID accountID, final UUID uuid) {
        return false;
    }

    @Override
    public boolean hasAccountPermission(final String pluginName, final UUID accountID, final UUID uuid, final AccountPermission permission) {
        return false;
    }

    @Override
    public boolean updateAccountPermission(final String pluginName, final UUID accountID, final UUID uuid, final AccountPermission permission, final boolean value) {
        return false;
    }

    private EconomyResponse transact(
            final UUID accountID, final BigDecimal amount, final Currency currency, final Transaction transaction
    ) {
        final var account = economyController.getAccount(accountID);
        final var rounded = Amounts.round(amount, currency);
        final var result = Blocking.transact(transaction.apply(account, rounded, currency), economyController.getName());
        if (result == null) return new EconomyResponse(amount, BigDecimal.ZERO, FAILURE, "The economy did not answer");
        final var balance = result.balance().orElseGet(() -> getBalance(accountID, currency));
        return new EconomyResponse(rounded, balance, result.successful() ? SUCCESS : FAILURE,
                Objects.requireNonNullElse(Messages.of(result), ""));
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
