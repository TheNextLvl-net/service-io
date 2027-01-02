package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.thenextlvl.diagnostics.Availability;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Impact;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Requirement;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.AccountDeletion;
import net.thenextlvl.service.economy.feature.Leaderboard;
import net.thenextlvl.service.economy.feature.TransactionHistory;
import org.jetbrains.annotations.Unmodifiable;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The scenarios of an {@link EconomyController}.
 */
final class EconomyScenarios {
    private static final String REFUSED = "the economy refused to create an account for a player who never joined";
    private static final Key<Optional<Boolean>> CREATED = Key.of("created");
    private static final Key<PlayerAccount> ACCOUNT = Key.of("account");
    private static final Key<Original> ORIGINAL = Key.of("original balance");

    private EconomyScenarios() {
    }

    static @Unmodifiable List<Scenario> create(
            final String subject, final EconomyController controller, final Players players
    ) {
        final var scenarios = new ArrayList<Scenario>();
        scenarios.add(CurrencyScenarios.create(subject, controller));
        scenarios.add(accounts(subject, controller));
        controller.getFeature(AccountCreation.class).ifPresent(creation ->
                scenarios.add(lifecycle(subject, controller, creation)));
        scenarios.add(playerAccount(subject, controller, players));
        return List.copyOf(scenarios);
    }

    private static Scenario accounts(final String subject, final EconomyController controller) {
        return Scenario.builder(subject, "accounts")
                .description("Loads every account and the ranking")
                .readOnly()
                .step("load accounts", scope -> controller.getAccounts()
                        .tap(accounts -> scope.note(accounts.size() + " account(s)")))
                .step("leaderboard", scope -> controller.require(Leaderboard.class)
                        .getTopAccounts(controller.getDefaultCurrency(), 0, 10).tap(top -> {
                            Expect.that(top.size() <= 10, "getTopAccounts returned more accounts than the limit");
                            for (var i = 1; i < top.size(); i++)
                                Expect.that(top.get(i - 1).balance().compareTo(top.get(i).balance()) >= 0,
                                        "getTopAccounts is not sorted by balance");
                            scope.note(top.size() + " account(s) ranked");
                        }))
                .onlyIf(scope -> controller.hasFeature(Leaderboard.class), "the economy has no ranking")
                .build();
    }

    /**
     * Creates an account for a player with a random name who never joined, so real accounts are never touched (see ADR 12).
     * Economies may refuse that, which skips the other steps. If the economy cannot delete accounts, the scenario leaves the account behind and only runs on request.
     */
    private static Scenario lifecycle(
            final String subject, final EconomyController controller, final AccountCreation creation
    ) {
        final var deletion = controller.getFeature(AccountDeletion.class);
        final var unused = Requirement.of("unused player",
                Effect.async(() -> controller.getPlugin().getServer().getOfflinePlayer(randomName()))
                        .flatMap(player -> controller.getAccount(player).exists().map(exists -> exists
                                ? Availability.unavailable("the economy has an account for every player")
                                : Availability.available(player))));
        final var scenario = AccountSteps.transactions(
                Scenario.builder(subject, "account lifecycle")
                        .description(deletion.isEmpty()
                                ? "Creates a disposable account and uses it; the economy cannot delete it, so it is emptied and left behind"
                                : "Creates a disposable account, uses it and deletes it again")
                        .impact(deletion.isEmpty() ? Impact.MUTATING : Impact.SELF_CLEANING)
                        .requires(unused)
                        .step("create account", CREATED, scope -> creation.createAccount(scope.get(unused))
                                .map(Optional::of)
                                .recover(IllegalStateException.class, refusal -> {
                                    scope.note("refused: " + refusal.getMessage());
                                    return Optional.empty();
                                }))
                        .step("find account", ACCOUNT, scope -> Effect.of(() -> {
                            Expect.that(scope.get(CREATED).orElseThrow(),
                                    "createAccount returned false for an account that did not exist");
                            return controller.getAccount(scope.get(unused));
                        }))
                        .onlyIf(scope -> scope.get(CREATED).isPresent(), REFUSED)
                        .step("account exists", scope -> scope.get(ACCOUNT).exists()
                                .tap(exists -> Expect.that(exists, "exists() is false after creating the account")))
                        .onlyIf(scope -> scope.find(ACCOUNT).isPresent(), REFUSED)
                        .step("create account again", scope -> creation.createAccount(scope.get(unused))
                                .tap(created -> Expect.that(
                                        !created, "createAccount returned true for an existing account"
                                )))
                        .onlyIf(scope -> scope.find(ACCOUNT).isPresent(), REFUSED)
                        .check("owner and currency", scope -> {
                            final var account = scope.get(ACCOUNT);
                            Expect.equal(scope.get(unused).getUniqueId(), account.getOwner(), "getOwner");
                            Expect.that(account.canHold(controller.getDefaultCurrency()),
                                    "the account cannot hold the default currency");
                        })
                        .onlyIf(scope -> scope.find(ACCOUNT).isPresent(), REFUSED),
                ACCOUNT
        );
        if (deletion.isEmpty()) return scenario
                .cleanup("empty account", ACCOUNT, account -> AccountSteps.setBalance(account, BigDecimal.ZERO))
                .build();
        return scenario
                .cleanup("delete account", ACCOUNT, account -> deletion.get()
                        .deleteAccount(account.getOwner())
                        .tap(deleted ->
                                Expect.that(deleted, "the disposable account " + account.getOwner()
                                        + " could not be deleted and remains in " + controller.getName())))
                .cleanup("account is gone", ACCOUNT, account -> account.exists().tap(exists ->
                        Expect.that(!exists, "the account " + account.getOwner() + " exists after deleting it")))
                .build();
    }

    /**
     * Changes the balance of an online player, which works for economies that cannot create accounts, and restores it.
     */
    private static Scenario playerAccount(
            final String subject, final EconomyController controller, final Players players
    ) {
        final var player = players.requirement();
        return AccountSteps.transactions(
                        Scenario.builder(subject, "player account")
                                .description("Changes the balance of an online player and restores it")
                                .mutating()
                                .requires(player)
                                .setup("remember the balance", ORIGINAL, scope -> {
                                    final var account = controller.getAccount(scope.get(player));
                                    return account.getBalance().map(balance -> new Original(account, balance));
                                })
                                .step("account exists", ACCOUNT, scope -> {
                                    final var account = scope.get(ORIGINAL).account();
                                    return account.exists().map(exists -> {
                                        Expect.that(exists, "an online player has no account");
                                        return account;
                                    });
                                })
                                .check("cached balance", scope -> scope.note("cached balance: "
                                        + scope.get(ACCOUNT).getCachedBalance()
                                                .map(BigDecimal::toPlainString).orElse("not in memory"))),
                        ACCOUNT
                )
                .step("transaction history", scope -> controller.require(TransactionHistory.class)
                        .getTransactions(scope.get(ACCOUNT).getOwner(), 10)
                        .tap(transactions -> scope.note(transactions.size() + " transaction(s) recorded")))
                .onlyIf(scope -> controller.hasFeature(TransactionHistory.class),
                        "the economy has no transaction history")
                .cleanup("restore the balance", ORIGINAL, original ->
                        AccountSteps.setBalance(original.account(),
                                controller.getDefaultCurrency().round(original.balance())))
                .build();
    }

    /**
     * Makes a name of 16 characters, the most that economies accept. Looking a player up by it gives them an id and a
     * name, because some economies refuse accounts without a name.
     */
    private static String randomName() {
        return "sio_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private record Original(PlayerAccount account, BigDecimal balance) {
    }
}
