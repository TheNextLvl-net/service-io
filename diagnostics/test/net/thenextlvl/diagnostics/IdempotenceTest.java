package net.thenextlvl.diagnostics;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdempotenceTest extends DiagnosticsTestBase {
    private static final Key<UUID> ID = Key.of("id");
    private static final Key<UUID> ACCOUNT = Key.of("account");

    private final FakeBank bank = new FakeBank();

    private Scenario lifecycle() {
        return Scenario.builder("economy: FakeBank", "account lifecycle")
                .description("Creates a disposable account, deposits into it and deletes it")
                .selfCleaning()
                .setup("pick an unused id", ID, scope -> {
                    final var id = UUID.randomUUID();
                    return bank.balance(id).map(balance -> {
                        Expect.absent(balance, "account for a random id");
                        return id;
                    });
                })
                .step("create account", ACCOUNT, scope -> bank.create(scope.get(ID)))
                .step("deposit 10", scope -> bank.deposit(scope.get(ACCOUNT), BigDecimal.TEN))
                .within(Duration.ofMillis(200))
                .step("balance is 10", scope -> bank.balance(scope.get(ACCOUNT))
                        .map(balance -> Expect.equal(BigDecimal.TEN, Expect.present(balance, "balance"), "balance")))
                .cleanup("delete account", ACCOUNT, id -> bank.delete(id)
                        .tap(deleted -> Expect.that(deleted, "account " + id + " could not be deleted")))
                .cleanup("account is gone", ACCOUNT, id -> bank.balance(id)
                        .tap(balance -> Expect.absent(balance, "account " + id)))
                .build();
    }

    @Test
    void repeatedRunsGiveTheSameReportAndLeaveNoTrace() {
        diagnostics.register(lifecycle());
        final var first = run(Selection.backgroundSafe(), RunOptions.defaults());
        assertTrue(bank.accounts.isEmpty());
        final var second = run(Selection.backgroundSafe(), RunOptions.defaults());
        assertTrue(bank.accounts.isEmpty());
        assertEquals(Status.PASSED, first.reports().getFirst().status(), TextFormat.format(first));
        assertEquals(first.normalized(), second.normalized());
    }

    @Test
    void failuresAreReproducibleAndStillClean() {
        bank.failDeposit = true;
        diagnostics.register(lifecycle());
        final var first = runAll();
        final var second = runAll();
        assertEquals(Status.FAILED, first.reports().getFirst().status());
        assertEquals("step 'deposit 10' failed: the bank is closed", first.reports().getFirst().message());
        assertEquals(first.normalized(), second.normalized());
        assertTrue(bank.accounts.isEmpty());
    }

    @Test
    void timeoutsAreReproducibleAndStillClean() {
        bank.hangOnDeposit = true;
        diagnostics.register(lifecycle());
        final var first = runAll();
        final var second = runAll();
        assertEquals(Status.TIMED_OUT, first.reports().getFirst().status());
        assertEquals(first.normalized(), second.normalized());
        assertTrue(bank.accounts.isEmpty());
    }

    @Test
    void leftoverStateIsVisible() {
        bank.refuseDeletion = true;
        diagnostics.register(lifecycle());
        final var first = runAll();
        final var report = first.reports().getFirst();
        assertEquals(Status.CLEANUP_FAILED, report.status());
        assertEquals(Status.FAILED, step(report, "delete account").status());
        assertEquals(Status.FAILED, step(report, "account is gone").status());
        assertEquals(1, bank.accounts.size());
        assertTrue(sink.reports.contains(report));
        assertTrue(first.problems().contains(report));
    }
}
