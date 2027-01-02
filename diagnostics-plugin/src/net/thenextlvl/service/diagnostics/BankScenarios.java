package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankAction;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.bank.feature.BankManagement;
import net.thenextlvl.service.economy.bank.feature.BankMembers;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The scenarios of a {@link BankController}.
 */
final class BankScenarios {
    private static final Key<Bank> BANK = Key.of("bank");

    private BankScenarios() {
    }

    static @Unmodifiable List<Scenario> create(
            final String subject, final BankController controller, final Players players
    ) {
        final var scenarios = new ArrayList<Scenario>();
        scenarios.add(CurrencyScenarios.create(subject, controller));
        scenarios.add(banks(subject, controller));
        controller.getFeature(BankManagement.class).ifPresent(management ->
                scenarios.add(lifecycle(subject, controller, management, players)));
        return List.copyOf(scenarios);
    }

    private static Scenario banks(final String subject, final BankController controller) {
        return Scenario.builder(subject, "banks")
                .description("Loads every bank")
                .readOnly()
                .step("load banks", scope -> controller.getBanks()
                        .tap(banks -> scope.note(banks.size() + " bank(s)")))
                .build();
    }

    /**
     * Creates a bank with a random name. Many bank plugins only know players who joined the server, so an online player
     * owns it while the scenario runs, which is why it only runs on request.
     */
    private static Scenario lifecycle(
            final String subject, final BankController controller,
            final BankManagement management, final Players players
    ) {
        final var player = players.requirement();
        return AccountSteps.transactions(
                        Scenario.builder(subject, "bank lifecycle")
                                .description(
                                        "Creates a disposable bank for an online player, uses it and deletes it again"
                                )
                                .mutating()
                                .requires(player)
                                .step("create bank", BANK, scope -> management.createBank(
                                        Checks.disposableName("sio-"), scope.get(player).getUniqueId()
                                ))
                                .check("owner", scope -> Expect.equal(scope.get(player).getUniqueId(),
                                        Expect.present(scope.get(BANK).getOwner(), "getOwner"), "getOwner"))
                                .step("find bank by id", scope -> controller.getBank(scope.get(BANK).getId())
                                        .tap(found -> Expect.equal(scope.get(BANK).getId(),
                                                Expect.present(found, "getBank(id)").getId(), "id of the found bank")))
                                .step("find bank by owner", scope -> controller.getBanks(scope.get(player))
                                        .tap(banks -> Expect.that(
                                                banks.stream().anyMatch(
                                                        bank -> bank.getId().equals(scope.get(BANK).getId())
                                                ),
                                                "getBanks(player) does not contain the new bank"
                                        )))
                                .step("owner is allowed to withdraw", scope -> scope.get(BANK)
                                        .isAllowed(scope.get(player).getUniqueId(), BankAction.WITHDRAW)
                                        .tap(allowed -> Expect.that(allowed, "the owner is not allowed to withdraw"))),
                        BANK
                )
                .step("members", scope -> members(scope.get(BANK).require(BankMembers.class)))
                .onlyIf(scope -> scope.find(BANK).filter(bank -> bank.hasFeature(BankMembers.class)).isPresent(),
                        "the bank has no members")
                .cleanup("delete bank", BANK, bank -> management.deleteBank(bank.getId()).tap(deleted ->
                        Expect.that(deleted, "the disposable bank '" + bank.getName()
                                + "' could not be deleted and remains in " + controller.getName())))
                .cleanup("bank is gone", BANK, bank -> controller.getBank(bank.getId())
                        .tap(found -> Expect.absent(found, "bank '" + bank.getName() + "' after deleting it")))
                .build();
    }

    private static Effect<?> members(final BankMembers bank) {
        final var member = UUID.randomUUID();
        return bank.addMember(member)
                .tap(added -> Expect.that(added, "addMember returned false"))
                .andThen(bank.getMembers())
                .tap(members -> Expect.that(members.contains(member), "getMembers() does not contain the added member"))
                .andThen(bank.removeMember(member))
                .tap(removed -> Expect.that(removed, "removeMember returned false"))
                .andThen(bank.getMembers())
                .tap(members -> Expect.that(
                        !members.contains(member), "getMembers() still contains the removed member"
                ));
    }
}
