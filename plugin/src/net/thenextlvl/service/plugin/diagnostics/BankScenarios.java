package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.currency.Currency;

import java.util.List;
import java.util.UUID;

/**
 * The scenarios of a {@link BankController}.
 */
final class BankScenarios {
    private static final Key<Disposable> UNUSED = Key.of("unused name and owner");
    private static final Key<Bank> BANK = Key.of("bank");

    private BankScenarios() {
    }

    static List<Scenario> create(final String subject, final BankController controller) {
        return List.of(banks(subject, controller), lifecycle(subject, controller));
    }

    private static Scenario banks(final String subject, final BankController controller) {
        return Scenario.builder(subject, "banks")
                .description("Reads the capabilities and the default currency, counts and loads the banks")
                .readOnly()
                .check("capabilities", scope -> scope.note(Checks.capabilities(controller)))
                .check("default currency", scope -> {
                    final var currency = currency(controller);
                    Expect.that(!currency.getName().isBlank(), "the default currency has a blank name");
                    scope.note("default currency: " + currency.getName());
                })
                .check("cached banks", scope -> scope.note(controller.getBanks().size() + " bank(s) cached"))
                .step("load banks", scope -> controller.loadBanks()
                        .tap(banks -> scope.note(banks.size() + " bank(s) loaded")))
                .build();
    }

    /**
     * Creates a bank with a random name for a random owner, so no real bank or player is involved.
     */
    private static Scenario lifecycle(final String subject, final BankController controller) {
        return Scenario.builder(subject, "bank lifecycle")
                .description("Creates a disposable bank for a disposable owner, uses it and deletes it again")
                .selfCleaning()
                .setup("pick an unused name and owner", UNUSED, scope -> {
                    final var unused = new Disposable(Checks.disposableName("service-io-"), UUID.randomUUID());
                    Expect.absent(controller.getBank(unused.owner()), "bank of a random owner");
                    return controller.resolveBank(unused.name()).map(existing -> {
                        Expect.absent(existing, "bank with a random name");
                        return unused;
                    });
                })
                .step("create bank", BANK, scope -> controller.createBank(scope.get(UNUSED).owner(), scope.get(UNUSED).name()))
                .check("bank is cached", scope -> Expect.present(controller.getBank(scope.get(UNUSED).name()), "getBank(name)"))
                .check("name and owner", scope -> {
                    final var bank = scope.get(BANK);
                    Expect.that(bank.getName().equals(scope.get(UNUSED).name()), "getName() is not the name the bank was created with");
                    Expect.that(bank.getOwner().equals(scope.get(UNUSED).owner()), "getOwner() is not the owner the bank was created for");
                    scope.note("world: " + Checks.world(bank.getWorld().orElse(null), "global bank"));
                })
                .check("deposit 100", scope -> Checks.deposit(scope, scope.get(BANK), currency(controller), 100))
                .check("withdraw 50", scope -> Checks.withdraw(scope, scope.get(BANK), currency(controller), 50))
                .check("set balance to 1000", scope -> Checks.setBalance(scope.get(BANK), currency(controller), 1000))
                .check("withdraw more than the balance", scope ->
                        Checks.overdraw(scope, scope.get(BANK), currency(controller), 5000))
                .check("members", scope -> {
                    final var bank = scope.get(BANK);
                    final var member = UUID.randomUUID();
                    Expect.that(!bank.isMember(member), "a random player is a member");
                    Expect.that(bank.addMember(member), "addMember returned false");
                    Expect.that(bank.isMember(member), "isMember is false after addMember");
                    Expect.that(bank.getMembers().contains(member), "getMembers() does not contain the added member");
                    Expect.that(bank.removeMember(member), "removeMember returned false");
                    Expect.that(!bank.isMember(member), "isMember is still true after removeMember");
                })
                .check("deposit and withdrawal rights", scope -> {
                    final var bank = scope.get(BANK);
                    final var currency = currency(controller);
                    scope.note("owner can deposit 10: " + bank.canDeposit(bank.getOwner(), 10, currency));
                    scope.note("owner can withdraw 10: " + bank.canWithdraw(bank.getOwner(), 10, currency));
                })
                .step("load bank", scope -> controller.loadBank(scope.get(UNUSED).name())
                        .tap(bank -> Expect.present(bank, "loadBank(name)")))
                .step("resolve bank", scope -> controller.resolveBank(scope.get(UNUSED).name())
                        .tap(bank -> Expect.present(bank, "resolveBank(name)")))
                .cleanup("delete bank", BANK, bank -> controller.deleteBank(bank).tap(deleted ->
                        Expect.that(deleted, "the disposable bank '" + bank.getName() + "' with a balance of "
                                + bank.getBalance(currency(controller)).toPlainString() + " " + currency(controller).getName()
                                + " could not be deleted and remains in " + controller.getName())))
                .cleanup("bank is gone", BANK, bank -> Effect.defer(() -> controller.resolveBank(bank.getName())
                        .tap(found -> Expect.absent(found, "bank '" + bank.getName() + "' after deleting it"))))
                .build();
    }

    private static Currency currency(final BankController controller) {
        return controller.getCurrencyController().getDefaultCurrency();
    }

    private record Disposable(String name, UUID owner) {
    }
}
