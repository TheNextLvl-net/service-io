package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Impact;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.plugin.wrapper.service.EconomyServiceWrapper;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The scenarios of an {@link EconomyController}.
 */
final class EconomyScenarios {
    private static final Key<UUID> ID = Key.of("unused id");
    private static final Key<Account> ACCOUNT = Key.of("account");

    private EconomyScenarios() {
    }

    static List<Scenario> create(final String subject, final EconomyController controller) {
        return List.of(currencies(subject, controller), accounts(subject, controller), lifecycle(subject, controller));
    }

    private static Scenario currencies(final String subject, final EconomyController controller) {
        return Scenario.builder(subject, "currencies")
                .description("Reads the capabilities and the default currency and looks the currency up")
                .readOnly()
                .check("capabilities", scope -> scope.note(Checks.capabilities(controller)))
                .check("default currency", scope -> {
                    final var currency = defaultCurrency(controller);
                    Expect.that(!currency.getName().isBlank(), "the default currency has a blank name");
                    scope.note("default currency: " + currency.getName());
                })
                .check("currency lookup", scope -> {
                    final var currencies = controller.getCurrencyController();
                    final var name = currencies.getDefaultCurrency().getName();
                    final var found = Expect.present(currencies.getCurrency(name), "getCurrency('" + name + "')");
                    Expect.equal(name, found.getName(), "name of the currency found by name");
                    Expect.that(currencies.currencyExists(name), "currencyExists('" + name + "') is false");
                    Expect.that(currencies.getCurrencies().anyMatch(currency -> currency.getName().equals(name)),
                            "getCurrencies() does not contain the default currency");
                    scope.note(currencies.getCurrencies().count() + " currency/currencies");
                })
                .check("currency details", scope -> {
                    final var currency = defaultCurrency(controller);
                    scope.note("symbol: " + Checks.plain(currency.getSymbol()));
                    final var digits = currency.getFractionalDigits();
                    scope.note("fractional digits: " + (digits.isPresent() ? String.valueOf(digits.getAsInt()) : "unlimited"));
                    scope.note("singular: " + currency.getDisplayNameSingular(Locale.US).map(Checks::plain).orElse("not provided"));
                    scope.note("plural: " + currency.getDisplayNamePlural(Locale.US).map(Checks::plain).orElse("not provided"));
                    Expect.equal(currency.getName(), currency.toData().name(), "toData().name()");
                    scope.note("format(1234.56): " + Checks.plain(currency.format(1234.56, Locale.US)));
                })
                .build();
    }

    private static Scenario accounts(final String subject, final EconomyController controller) {
        return Scenario.builder(subject, "accounts")
                .description("Counts the cached accounts and loads every account")
                .readOnly()
                .check("cached accounts", scope -> scope.note(controller.getAccounts().size() + " account(s) cached"))
                .step("load accounts", scope -> controller.loadAccounts()
                        .tap(accounts -> scope.note(accounts.size() + " account(s) loaded")))
                .build();
    }

    /**
     * Creates an account for a random id that no player has, so real accounts are never touched (see ADR 6).
     * Economies bridged from Vault cannot delete accounts, so there the scenario leaves the account behind and only
     * runs on request.
     */
    private static Scenario lifecycle(final String subject, final EconomyController controller) {
        final var impact = controller instanceof EconomyServiceWrapper ? Impact.MUTATING : Impact.SELF_CLEANING;
        final var scenario = Scenario.builder(subject, "account lifecycle")
                .description(impact == Impact.MUTATING
                        ? "Creates a disposable account and uses it; Vault cannot delete it, so it is emptied and left behind"
                        : "Creates a disposable account, uses it and deletes it again")
                .impact(impact)
                .setup("pick an unused id", ID, scope -> {
                    final var id = UUID.randomUUID();
                    return controller.resolveAccount(id).map(existing -> {
                        Expect.absent(existing, "account for a random id");
                        return id;
                    });
                })
                .step("create account", ACCOUNT, scope -> controller.createAccount(scope.get(ID)))
                .check("account is cached", scope -> Expect.present(controller.getAccount(scope.get(ID)), "getAccount"))
                .check("owner and world", scope -> {
                    final var account = scope.get(ACCOUNT);
                    Expect.equal(scope.get(ID), account.getOwner(), "getOwner");
                    scope.note("world: " + Checks.world(account.getWorld().orElse(null), "global account"));
                })
                .check("balance and capacity", scope -> {
                    final var account = scope.get(ACCOUNT);
                    final var currency = controller.getCurrencyController().getDefaultCurrency();
                    scope.note("starting balance: " + account.getBalance(currency).toPlainString());
                    Expect.that(account.canHold(currency), "the account cannot hold " + currency.getName());
                })
                .check("deposit 100", scope -> Checks.deposit(scope, scope.get(ACCOUNT), defaultCurrency(controller), 100))
                .check("withdraw 50", scope -> Checks.withdraw(scope, scope.get(ACCOUNT), defaultCurrency(controller), 50))
                .check("set balance to 1000", scope -> Checks.setBalance(scope.get(ACCOUNT), defaultCurrency(controller), 1000))
                .check("withdraw more than the balance", scope ->
                        Checks.overdraw(scope, scope.get(ACCOUNT), defaultCurrency(controller), 5000))
                .step("load account", scope -> controller.loadAccount(scope.get(ID))
                        .tap(account -> Expect.present(account, "loadAccount")))
                .step("resolve account", scope -> controller.resolveAccount(scope.get(ID))
                        .tap(account -> Expect.present(account, "resolveAccount")));
        if (impact == Impact.MUTATING) return scenario
                .cleanup("empty account", ACCOUNT, account -> Effect.run(() ->
                        Checks.setBalance(account, defaultCurrency(controller), 0)))
                .build();
        return scenario
                .cleanup("delete account", ACCOUNT, account -> controller.deleteAccount(account).tap(deleted -> {
                    if (deleted) return;
                    final var currency = controller.getCurrencyController().getDefaultCurrency();
                    throw Expect.fail("the disposable account " + account.getOwner() + " with a balance of "
                            + account.getBalance(currency).toPlainString() + " " + currency.getName()
                            + " could not be deleted and remains in " + controller.getName());
                }))
                .cleanup("account is gone", ACCOUNT, account -> Effect.defer(() -> {
                    Expect.absent(controller.getAccount(account.getOwner()), "cached account " + account.getOwner() + " after deleting it");
                    return controller.loadAccount(account.getOwner())
                            .tap(loaded -> Expect.absent(loaded, "account " + account.getOwner() + " after deleting it"));
                }))
                .build();
    }

    private static Currency defaultCurrency(final EconomyController controller) {
        return controller.getCurrencyController().getDefaultCurrency();
    }
}
