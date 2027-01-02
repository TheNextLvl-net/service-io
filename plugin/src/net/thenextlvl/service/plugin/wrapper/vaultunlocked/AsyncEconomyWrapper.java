package net.thenextlvl.service.plugin.wrapper.vaultunlocked;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault2.economy.AccountPermission;
import net.milkbowl.vault2.economy.AsyncEconomy;
import net.milkbowl.vault2.economy.EconomyResponse;
import net.milkbowl.vault2.economy.MultiEconomyResponse;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.AccountDeletion;
import net.thenextlvl.service.plugin.wrapper.Amounts;
import org.bukkit.Server;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import static net.milkbowl.vault2.economy.EconomyResponse.ResponseType.FAILURE;

/**
 * An economy on the asynchronous API of VaultUnlocked. Nothing waits here: a call returns while the economy works, and
 * a problem of the economy completes the future exceptionally.
 * <p>
 * ServiceIO has no balances per world and no shared accounts, so worlds are ignored and shared accounts refused.
 */
@NullMarked
final class AsyncEconomyWrapper implements AsyncEconomy {
    private final EconomyController controller;
    private final @Nullable AccountCreation creation;
    private final Server server;

    AsyncEconomyWrapper(
            final EconomyController controller, @Nullable final AccountCreation creation, final Server server
    ) {
        this.controller = controller;
        this.creation = creation;
        this.server = server;
    }

    @Override
    public CompletableFuture<Boolean> createAccount(final UUID accountID, final String name, final boolean player) {
        return creation != null ? creation.createAccount(accountID).toFuture() : refused();
    }

    @Override
    public CompletableFuture<Boolean> createAccount(
            final UUID accountID, final String name, final String worldName, final boolean player
    ) {
        return createAccount(accountID, name, player);
    }

    @Override
    public CompletableFuture<Map<UUID, String>> getUUIDNameMap() {
        return controller.getAccounts()
                .map(accounts -> VaultUnlockedEconomyServiceWrapper.names(accounts, server))
                .toFuture();
    }

    @Override
    public CompletableFuture<Optional<String>> getAccountName(final UUID accountID) {
        return controller.getAccount(accountID)
                .exists()
                .map(exists -> exists
                        ? Optional.ofNullable(server.getOfflinePlayer(accountID).getName())
                        : Optional.<String>empty())
                .toFuture();
    }

    @Override
    public CompletableFuture<Boolean> hasAccount(final UUID accountID) {
        return controller.getAccount(accountID).exists().toFuture();
    }

    @Override
    public CompletableFuture<Boolean> hasAccount(final UUID accountID, final String worldName) {
        return hasAccount(accountID);
    }

    @Override
    public CompletableFuture<Boolean> renameAccount(final String pluginName, final UUID accountID, final String name) {
        return refused();
    }

    @Override
    public CompletableFuture<Boolean> deleteAccount(final String pluginName, final UUID accountID) {
        return controller.getFeature(AccountDeletion.class)
                .map(deletion -> deletion.deleteAccount(accountID).toFuture())
                .orElseGet(AsyncEconomyWrapper::refused);
    }

    @Override
    public CompletableFuture<Boolean> accountSupportsCurrency(
            final String pluginName, final UUID accountID, final String currency
    ) {
        final var account = controller.getAccount(accountID);
        return controller.getCurrency(currency).filter(account::canHold).isPresent()
                ? account.exists().toFuture()
                : refused();
    }

    @Override
    public CompletableFuture<Boolean> accountSupportsCurrency(
            final String pluginName, final UUID accountID, final String currency, final String world
    ) {
        return accountSupportsCurrency(pluginName, accountID, currency);
    }

    @Override
    public CompletableFuture<BigDecimal> balance(final String pluginName, final UUID accountID) {
        return balance(accountID, controller.getDefaultCurrency()).toFuture();
    }

    @Override
    public CompletableFuture<BigDecimal> balance(final String pluginName, final UUID accountID, final String world) {
        return balance(pluginName, accountID);
    }

    @Override
    public CompletableFuture<BigDecimal> balance(
            final String pluginName, final UUID accountID, final String world, final String currency
    ) {
        return balance(accountID, currencyOrDefault(currency)).toFuture();
    }

    @Override
    public CompletableFuture<Boolean> has(final String pluginName, final UUID accountID, final BigDecimal amount) {
        return balance(accountID, controller.getDefaultCurrency())
                .map(balance -> balance.compareTo(amount) >= 0)
                .toFuture();
    }

    @Override
    public CompletableFuture<Boolean> has(
            final String pluginName, final UUID accountID, final String world, final BigDecimal amount
    ) {
        return has(pluginName, accountID, amount);
    }

    @Override
    public CompletableFuture<Boolean> has(
            final String pluginName, final UUID accountID, final String world,
            final String currency, final BigDecimal amount
    ) {
        return balance(accountID, currencyOrDefault(currency))
                .map(balance -> balance.compareTo(amount) >= 0)
                .toFuture();
    }

    @Override
    public CompletableFuture<EconomyResponse> set(
            final String pluginName, final UUID accountID, final BigDecimal amount
    ) {
        return transact(accountID, amount, controller.getDefaultCurrency(), Account::setBalance).toFuture();
    }

    @Override
    public CompletableFuture<EconomyResponse> set(
            final String pluginName, final UUID accountID, final String world, final BigDecimal amount
    ) {
        return set(pluginName, accountID, amount);
    }

    @Override
    public CompletableFuture<EconomyResponse> set(
            final String pluginName, final UUID accountID, final String world,
            final String currency, final BigDecimal amount
    ) {
        return in(currency, amount, found -> transact(accountID, amount, found, Account::setBalance));
    }

    @Override
    public CompletableFuture<EconomyResponse> withdraw(
            final String pluginName, final UUID accountID, final BigDecimal amount
    ) {
        return transact(accountID, amount, controller.getDefaultCurrency(), Account::withdraw).toFuture();
    }

    @Override
    public CompletableFuture<EconomyResponse> withdraw(
            final String pluginName, final UUID accountID, final String world, final BigDecimal amount
    ) {
        return withdraw(pluginName, accountID, amount);
    }

    @Override
    public CompletableFuture<EconomyResponse> withdraw(
            final String pluginName, final UUID accountID, final String world,
            final String currency, final BigDecimal amount
    ) {
        return in(currency, amount, found -> transact(accountID, amount, found, Account::withdraw));
    }

    @Override
    public CompletableFuture<EconomyResponse> deposit(
            final String pluginName, final UUID accountID, final BigDecimal amount
    ) {
        return transact(accountID, amount, controller.getDefaultCurrency(), Account::deposit).toFuture();
    }

    @Override
    public CompletableFuture<EconomyResponse> deposit(
            final String pluginName, final UUID accountID, final String world, final BigDecimal amount
    ) {
        return deposit(pluginName, accountID, amount);
    }

    @Override
    public CompletableFuture<EconomyResponse> deposit(
            final String pluginName, final UUID accountID, final String world,
            final String currency, final BigDecimal amount
    ) {
        return in(currency, amount, found -> transact(accountID, amount, found, Account::deposit));
    }

    @Override
    public CompletableFuture<EconomyResponse> canWithdraw(
            final String pluginName, final UUID accountID, final BigDecimal amount
    ) {
        return canWithdraw(accountID, amount, controller.getDefaultCurrency()).toFuture();
    }

    @Override
    public CompletableFuture<EconomyResponse> canWithdraw(
            final String pluginName, final UUID accountID, final String world, final BigDecimal amount
    ) {
        return canWithdraw(pluginName, accountID, amount);
    }

    @Override
    public CompletableFuture<EconomyResponse> canWithdraw(
            final String pluginName, final UUID accountID, final String world,
            final String currency, final BigDecimal amount
    ) {
        return in(currency, amount, found -> canWithdraw(accountID, amount, found));
    }

    /**
     * {@inheritDoc}
     * <p>
     * An economy can refuse a deposit for reasons ServiceIO cannot know in advance, such as a limit.
     */
    @Override
    public CompletableFuture<EconomyResponse> canDeposit(
            final String pluginName, final UUID accountID, final BigDecimal amount
    ) {
        return CompletableFuture.completedFuture(VaultUnlockedEconomyServiceWrapper.unknownDeposit());
    }

    @Override
    public CompletableFuture<EconomyResponse> canDeposit(
            final String pluginName, final UUID accountID, final String world, final BigDecimal amount
    ) {
        return canDeposit(pluginName, accountID, amount);
    }

    @Override
    public CompletableFuture<EconomyResponse> canDeposit(
            final String pluginName, final UUID accountID, final String world,
            final String currency, final BigDecimal amount
    ) {
        return canDeposit(pluginName, accountID, amount);
    }

    @Override
    public CompletableFuture<MultiEconomyResponse> transfer(
            final String pluginName, final UUID from, final UUID to, final BigDecimal amount
    ) {
        return transfer(from, to, amount, controller.getDefaultCurrency()).toFuture();
    }

    @Override
    public CompletableFuture<MultiEconomyResponse> transfer(
            final String pluginName, final UUID from, final UUID to, final String worldName, final BigDecimal amount
    ) {
        return transfer(pluginName, from, to, amount);
    }

    @Override
    public CompletableFuture<MultiEconomyResponse> transfer(
            final String pluginName, final UUID from, final UUID to,
            final String worldName, final String currency, final BigDecimal amount
    ) {
        return controller.getCurrency(currency)
                .map(found -> transfer(from, to, amount, found).toFuture())
                .orElseGet(() -> CompletableFuture.completedFuture(
                        new MultiEconomyResponse(amount, FAILURE, "Currency not found")
                ));
    }

    @Override
    public CompletableFuture<Boolean> createSharedAccount(
            final String pluginName, final UUID accountID, final String name, final UUID owner
    ) {
        return refused();
    }

    @Override
    public CompletableFuture<List<UUID>> accountsWithOwnerOf(final String pluginName, final UUID accountID) {
        return CompletableFuture.completedFuture(List.of());
    }

    @Override
    public CompletableFuture<List<UUID>> accountsWithMembershipTo(final String pluginName, final UUID accountID) {
        return CompletableFuture.completedFuture(List.of());
    }

    @Override
    public CompletableFuture<List<UUID>> accountsWithAccessTo(
            final String pluginName, final UUID accountID, final AccountPermission... permissions
    ) {
        return CompletableFuture.completedFuture(List.of());
    }

    @Override
    public CompletableFuture<Boolean> isAccountOwner(final String pluginName, final UUID accountID, final UUID uuid) {
        return CompletableFuture.completedFuture(accountID.equals(uuid));
    }

    @Override
    public CompletableFuture<Boolean> setOwner(final String pluginName, final UUID accountID, final UUID uuid) {
        return refused();
    }

    @Override
    public CompletableFuture<Boolean> isAccountMember(final String pluginName, final UUID accountID, final UUID uuid) {
        return isAccountOwner(pluginName, accountID, uuid);
    }

    @Override
    public CompletableFuture<Boolean> addAccountMember(final String pluginName, final UUID accountID, final UUID uuid) {
        return refused();
    }

    @Override
    public CompletableFuture<Boolean> addAccountMember(
            final String pluginName, final UUID accountID, final UUID uuid,
            final AccountPermission... initialPermissions
    ) {
        return refused();
    }

    @Override
    public CompletableFuture<Boolean> removeAccountMember(
            final String pluginName, final UUID accountID, final UUID uuid
    ) {
        return refused();
    }

    @Override
    public CompletableFuture<Boolean> hasAccountPermission(
            final String pluginName, final UUID accountID, final UUID uuid, final AccountPermission permission
    ) {
        return refused();
    }

    @Override
    public CompletableFuture<Boolean> updateAccountPermission(
            final String pluginName, final UUID accountID, final UUID uuid,
            final AccountPermission permission, final boolean value
    ) {
        return refused();
    }

    private static CompletableFuture<Boolean> refused() {
        return CompletableFuture.completedFuture(false);
    }

    private Currency currencyOrDefault(final String name) {
        return controller.getCurrency(name).orElseGet(controller::getDefaultCurrency);
    }

    private CompletableFuture<EconomyResponse> in(
            final String currency, final BigDecimal amount, final Function<Currency, Effect<EconomyResponse>> action
    ) {
        return controller.getCurrency(currency).map(found -> action.apply(found).toFuture())
                .orElseGet(() -> CompletableFuture.completedFuture(
                        new EconomyResponse(amount, BigDecimal.ZERO, FAILURE, "Currency not found")
                ));
    }

    private Effect<BigDecimal> balance(final UUID accountID, final Currency currency) {
        return Effect.defer(() -> {
            final var account = controller.getAccount(accountID);
            return account.getCachedBalance(currency)
                    .map(Effect::succeed)
                    .orElseGet(() -> account.getBalance(currency));
        });
    }

    private Effect<EconomyResponse> transact(
            final UUID accountID, final BigDecimal amount, final Currency currency,
            final VaultUnlockedEconomyServiceWrapper.Transaction transaction
    ) {
        final var rounded = Amounts.round(amount, currency);
        return transaction.apply(controller.getAccount(accountID), rounded, currency).flatMap(
                result -> balance(result, accountID, currency)
                        .map(balance -> VaultUnlockedEconomyServiceWrapper.response(result, rounded, balance))
        );
    }

    private Effect<BigDecimal> balance(final TransactionResult result, final UUID accountID, final Currency currency) {
        return result.balance()
                .map(Effect::succeed)
                .orElseGet(() -> controller.getAccount(accountID).getBalance(currency));
    }

    private Effect<EconomyResponse> canWithdraw(
            final UUID accountID, final BigDecimal amount, final Currency currency
    ) {
        return controller.getAccount(accountID).getBalance(currency)
                .map(balance -> VaultUnlockedEconomyServiceWrapper.canWithdraw(balance, amount));
    }

    private Effect<MultiEconomyResponse> transfer(
            final UUID from, final UUID to, final BigDecimal amount, final Currency currency
    ) {
        final var rounded = Amounts.round(amount, currency);
        final var source = controller.getAccount(from);
        final var target = controller.getAccount(to);
        return source.transfer(target, rounded, currency).flatMap(result -> {
            final var response = VaultUnlockedEconomyServiceWrapper.response(result, rounded);
            if (!result.successful()) return Effect.succeed(response);
            return source.getBalance(currency).zip(target.getBalance(currency), (left, right) -> {
                response.addBalance(from, left);
                response.addBalance(to, right);
                return response;
            });
        });
    }
}
