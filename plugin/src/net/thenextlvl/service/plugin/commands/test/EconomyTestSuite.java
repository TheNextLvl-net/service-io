package net.thenextlvl.service.plugin.commands.test;

import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.plugin.ServicePlugin;
import org.bukkit.OfflinePlayer;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class EconomyTestSuite extends TestSuite<EconomyController> {
    public EconomyTestSuite(final ServicePlugin plugin, final CommandSourceStack source, final EconomyController controller) {
        super(plugin, source, controller);
    }

    @Override
    protected void setup() {
        test("getCapabilities", this::testGetCapabilities);
        test("getDefaultCurrency", this::testGetDefaultCurrency);
        test("getCurrencies", this::testGetCurrencies);
        test("getCurrency", this::testGetCurrency);
        test("currencySymbol", this::testCurrencySymbol);
        test("currencyFractionalDigits", this::testCurrencyFractionalDigits);
        test("currencyDisplayNames", this::testCurrencyDisplayNames);
        test("currencyToData", this::testCurrencyToData);
        test("formatCurrency", this::testFormatCurrency);
        test("getAccounts", this::testGetAccounts);
        asyncTest("loadAccounts", this::testLoadAccounts);
        asyncTest("accountLifecycle", this::testAccountLifecycle);
    }

    private void testGetCapabilities() {
        final var capabilities = controller.getCapabilities();
        pass("getCapabilities", capabilities.isEmpty() ? "no capabilities" : capabilities.toString());
    }

    private void testGetDefaultCurrency() {
        final var currency = controller.getCurrencyController().getDefaultCurrency();
        pass("getDefaultCurrency", currency.getName());
    }

    private void testGetCurrencies() {
        final var currencies = controller.getCurrencyController().getCurrencies();
        pass("getCurrencies", currencies.count() + " currency/currencies");
    }

    private void testGetCurrency() {
        final var currency = controller.getCurrencyController().getDefaultCurrency();
        final var lookup = controller.getCurrencyController().getCurrency(currency.getName());
        assertTrue(lookup.isPresent(), "getCurrency");
    }

    private void testCurrencySymbol() {
        final var currency = controller.getCurrencyController().getDefaultCurrency();
        final var symbol = currency.getSymbol();
        source.getSender().sendMessage(Component.text(" ✓ ", NamedTextColor.GREEN)
                .append(Component.text("getSymbol() → ", NamedTextColor.GRAY))
                .append(symbol));
    }

    private void testCurrencyFractionalDigits() {
        final var currency = controller.getCurrencyController().getDefaultCurrency();
        final var digits = currency.getFractionalDigits();
        pass("getFractionalDigits", digits.isPresent() ? String.valueOf(digits.getAsInt()) : "unlimited");
    }

    private void testCurrencyDisplayNames() {
        final var currency = controller.getCurrencyController().getDefaultCurrency();
        final var audience = source.getSender();

        final var singular = currency.getDisplayNameSingular(audience);
        if (singular.isPresent()) {
            source.getSender().sendMessage(Component.text(" ✓ ", NamedTextColor.GREEN)
                    .append(Component.text("getDisplayNameSingular() → ", NamedTextColor.GRAY))
                    .append(singular.get()));
        } else {
            skip("getDisplayNameSingular", "not provided");
        }

        final var plural = currency.getDisplayNamePlural(audience);
        if (plural.isPresent()) {
            source.getSender().sendMessage(Component.text(" ✓ ", NamedTextColor.GREEN)
                    .append(Component.text("getDisplayNamePlural() → ", NamedTextColor.GRAY))
                    .append(plural.get()));
        } else {
            skip("getDisplayNamePlural", "not provided");
        }
    }

    private void testCurrencyToData() {
        final var currency = controller.getCurrencyController().getDefaultCurrency();
        final var data = currency.toData();
        assertEquals(currency.getName(), data.name(), "toData");
    }

    private void testFormatCurrency() {
        final var currency = controller.getCurrencyController().getDefaultCurrency();
        final var formatted = currency.format(1234.56, source.getSender());
        source.getSender().sendMessage(Component.text(" ✓ ", NamedTextColor.GREEN)
                .append(Component.text("format(1234.56) → ", NamedTextColor.GRAY))
                .append(formatted));
    }

    private void testGetAccounts() {
        final var accounts = controller.getAccounts();
        pass("getAccounts", accounts.size() + " account(s) cached");
    }

    private CompletableFuture<Void> testLoadAccounts() {
        return controller.loadAccounts().toFuture().thenAccept(accounts ->
                pass("loadAccounts", accounts.size() + " account(s) loaded"));
    }

    private CompletableFuture<Void> testAccountLifecycle() {
        final var currency = controller.getCurrencyController().getDefaultCurrency();
        final var player = plugin.getServer().getOfflinePlayer(UUID.randomUUID());

        return controller.resolveAccount(player).toFuture().thenCompose(existing -> {
            if (existing.isEmpty()) return controller.createAccount(player).toFuture();
            return CompletableFuture.failedFuture(new IllegalStateException(
                    "disposable account " + player.getUniqueId() + " unexpectedly exists"));
        }).thenCompose(account -> {
            pass("createAccount", "created disposable account " + player.getUniqueId());

            return lifecycle(
                    () -> assertAccountCached(player),
                    this::assertGetAccounts,
                    () -> assertAccountOwner(account, player),
                    () -> assertAccountWorld(account),
                    () -> assertBalance(account.getBalance(currency), currency),
                    () -> assertCanHold(account.canHold(currency), currency),
                    () -> assertDeposit(account, 100, currency),
                    () -> assertWithdraw(account, 50, currency),
                    () -> assertSetBalance(account, 1000, currency),
                    () -> assertInsufficientFunds(account.withdraw(5000, currency), currency)
            ).thenCompose(ignored -> lifecycleAsync(
                    () -> assertLoadAccount(player),
                    () -> assertResolveAccount(player),
                    () -> controller.deleteAccount(account).toFuture().thenAccept(deleted -> {
                        if (deleted) pass("deleteAccount", "deleted disposable account " + player.getUniqueId());
                        else {
                            final var leftover = "disposable account " + player.getUniqueId() + " with a balance of "
                                    + account.getBalance(currency).toPlainString() + " " + currency.getName()
                                    + " could not be deleted and remains in " + controller.getName();
                            fail("deleteAccount", leftover);
                            plugin.getComponentLogger().warn("Economy test: {}", leftover);
                        }

                        assertAccountNotCached(player);
                    })
            ));
        });
    }

    private void assertAccountCached(final OfflinePlayer player) {
        final var account = controller.getAccount(player);
        assertTrue(account.isPresent(), "getAccount");
    }

    private void assertAccountNotCached(final OfflinePlayer player) {
        final var account = controller.getAccount(player);
        assertTrue(account.isEmpty(), "getAccount (after delete)");
    }

    private void assertGetAccounts() {
        final var accounts = controller.getAccounts();
        pass("getAccounts", accounts.size() + " account(s) cached");
    }

    private void assertAccountOwner(final Account account, final OfflinePlayer player) {
        assertEquals(player.getUniqueId(), account.getOwner(), "getOwner");
    }

    private void assertAccountWorld(final Account account) {
        pass("getWorld", account.getWorld()
                .map(world -> world.key().asString())
                .orElse("global account (no world)"));
    }

    private void assertBalance(final BigDecimal balance, final Currency currency) {
        pass("getBalance", balance.toPlainString() + " " + currency.getName());
    }

    private void assertCanHold(final boolean canHold, final Currency currency) {
        assertTrue(canHold, "canHold");
    }

    private void assertDeposit(final Account account, final Number amount, final Currency currency) {
        final var balanceBefore = account.getBalance(currency);
        final var result = account.deposit(amount, currency);
        final var balanceAfter = account.getBalance(currency);

        assertTransactionResult("deposit(" + amount + ")", result, currency);

        final var expected = balanceBefore.add(new BigDecimal(amount.toString()));
        if (balanceAfter.compareTo(expected) == 0) {
            pass("deposit(" + amount + ") balance", balanceBefore.toPlainString() + " → " + balanceAfter.toPlainString());
        } else {
            fail("deposit(" + amount + ") balance", "expected " + expected.toPlainString() + " but got " + balanceAfter.toPlainString());
        }
    }

    private void assertWithdraw(final Account account, final Number amount, final Currency currency) {
        final var balanceBefore = account.getBalance(currency);
        final var result = account.withdraw(amount, currency);
        final var balanceAfter = account.getBalance(currency);

        assertTransactionResult("withdraw(" + amount + ")", result, currency);

        final var expected = balanceBefore.subtract(new BigDecimal(amount.toString()));
        if (balanceAfter.compareTo(expected) == 0) {
            pass("withdraw(" + amount + ") balance", balanceBefore.toPlainString() + " → " + balanceAfter.toPlainString());
        } else {
            fail("withdraw(" + amount + ") balance", "expected " + expected.toPlainString() + " but got " + balanceAfter.toPlainString());
        }
    }

    private void assertSetBalance(final Account account, final Number balance, final Currency currency) {
        final var result = account.setBalance(balance, currency);
        final var balanceAfter = account.getBalance(currency);

        assertTransactionResult("setBalance(" + balance + ")", result, currency);

        final var expected = new BigDecimal(balance.toString());
        if (balanceAfter.compareTo(expected) == 0) {
            pass("setBalance(" + balance + ") balance", balanceAfter.toPlainString());
        } else {
            fail("setBalance(" + balance + ") balance", "expected " + expected.toPlainString() + " but got " + balanceAfter.toPlainString());
        }
    }

    private void assertTransactionResult(final String name, final TransactionResult result, final Currency currency) {
        if (!result.successful()) {
            fail(name, "status: " + result.status());
            return;
        }
        if (!result.currency().getName().equals(currency.getName())) {
            fail(name + " currency", "expected " + currency.getName() + " but got " + result.currency().getName());
            return;
        }
        pass(name, "balance: " + result.balance() + " " + currency.getName());
    }

    private void assertInsufficientFunds(final TransactionResult result, final Currency currency) {
        if (result.status() == TransactionResult.Status.INSUFFICIENT_FUNDS)
            pass("withdraw(5000) insufficient", "correctly returned INSUFFICIENT_FUNDS");
        else if (result.successful())
            fail("withdraw(5000) insufficient", "should have failed but succeeded with balance: " + result.balance());
        else pass("withdraw(5000) insufficient", "returned " + result.status());
    }

    private CompletableFuture<Void> assertLoadAccount(final OfflinePlayer player) {
        return controller.loadAccount(player).toFuture().thenAccept(account -> {
            assertTrue(account.isPresent(), "loadAccount");
        });
    }

    private CompletableFuture<Void> assertResolveAccount(final OfflinePlayer player) {
        return controller.resolveAccount(player).toFuture().thenAccept(account -> {
            assertTrue(account.isPresent(), "resolveAccount");
        });
    }
}
