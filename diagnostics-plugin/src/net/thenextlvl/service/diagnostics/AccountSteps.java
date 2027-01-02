package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.Scope;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;

import java.math.BigDecimal;

/**
 * The steps that economy and bank scenarios use to check the transactions of an account.
 */
final class AccountSteps {
    private static final BigDecimal DEPOSIT = BigDecimal.valueOf(100);
    private static final BigDecimal WITHDRAWAL = BigDecimal.valueOf(50);
    private static final BigDecimal BALANCE = BigDecimal.valueOf(1000);
    private static final BigDecimal OVERDRAFT = BigDecimal.valueOf(5000);

    private AccountSteps() {
    }

    /**
     * Adds a deposit, withdrawals and balance changes, which leave the account with a balance of 1000.
     */
    static Scenario.Builder transactions(final Scenario.Builder scenario, final Key<? extends Account> key) {
        return scenario
                .step("deposit 100", scope -> change(scope, scope.get(key), DEPOSIT, true))
                .onlyIf(scope -> scope.find(key).isPresent(), "there is no account")
                .step("withdraw 50", scope -> change(scope, scope.get(key), WITHDRAWAL, false))
                .onlyIf(scope -> scope.find(key).isPresent(), "there is no account")
                .step("set balance to 1000", scope -> setBalance(scope.get(key), BALANCE))
                .onlyIf(scope -> scope.find(key).isPresent(), "there is no account")
                .step("withdraw more than the balance", scope -> overdraw(scope, scope.get(key)))
                .onlyIf(scope -> scope.find(key).isPresent(), "there is no account")
                .step("refuse a negative deposit", scope -> {
                    final var account = scope.get(key);
                    return account.deposit(BigDecimal.ONE.negate(), currency(account)).tap(result ->
                            Expect.equal(Status.INVALID_AMOUNT, result.status(), "status of deposit(-1)"));
                })
                .onlyIf(scope -> scope.find(key).isPresent(), "there is no account");
    }

    static Effect<TransactionResult> setBalance(final Account account, final BigDecimal balance) {
        final var currency = currency(account);
        final var what = "setBalance(" + balance.toPlainString() + ")";
        return account.setBalance(balance, currency)
                .tap(result -> succeeded(what, result))
                .flatMap(result -> account.getBalance(currency)
                        .tap(actual -> sameAmount(balance, actual, "balance after " + what))
                        .map(ignored -> result));
    }

    private static Effect<BigDecimal> change(
            final Scope scope, final Account account, final BigDecimal amount, final boolean deposit
    ) {
        final var currency = currency(account);
        final var what = (deposit ? "deposit(" : "withdraw(") + amount + ")";
        return account.getBalance(currency).flatMap(before ->
                (deposit ? account.deposit(amount, currency) : account.withdraw(amount, currency))
                        .tap(result -> succeeded(what, result))
                        .flatMap(result -> account.getBalance(currency).tap(after -> {
                            sameAmount(deposit ? before.add(amount) : before.subtract(amount), after,
                                    "balance after " + what);
                            result.balance()
                                    .ifPresent(balance -> sameAmount(after, balance, "balance reported by " + what));
                            scope.note("balance: " + before.toPlainString() + " -> " + after.toPlainString());
                        })));
    }

    private static Effect<BigDecimal> overdraw(final Scope scope, final Account account) {
        final var currency = currency(account);
        return account.getBalance(currency).flatMap(before -> account.withdraw(OVERDRAFT, currency)
                .flatMap(result -> account.getBalance(currency).tap(after -> {
                    Expect.that(!result.successful(), "withdraw(" + OVERDRAFT + ") succeeded with a balance of "
                            + before.toPlainString() + "; the balance is now " + after.toPlainString());
                    if (result.status() != Status.INSUFFICIENT_FUNDS)
                        scope.note("refused with " + result.status() + " instead of INSUFFICIENT_FUNDS");
                    sameAmount(before, after, "balance after the refused withdrawal");
                })));
    }

    private static void succeeded(final String what, final TransactionResult result) {
        Expect.that(result.successful(), what + " failed with status " + result.status()
                + result.message().map(message -> " (" + message + ")").orElse(""));
    }

    private static void sameAmount(final BigDecimal expected, final BigDecimal actual, final String what) {
        Expect.that(expected.compareTo(actual) == 0, what + " is " + actual.toPlainString()
                + " instead of " + expected.toPlainString());
    }

    private static Currency currency(final Account account) {
        return account.getCurrencyProvider().getDefaultCurrency();
    }
}
